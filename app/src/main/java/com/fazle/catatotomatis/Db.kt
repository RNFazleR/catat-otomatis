package com.fazle.catatotomatis

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import java.security.MessageDigest
import java.time.Instant

data class Category(val id: Long, val name: String)

data class Tx(
    val id: Long,
    val amount: Long,
    val type: String,
    val merchant: String?,
    val categoryId: Long?,
    val categoryName: String?,
    val occurredAt: String,
    val source: String?,
    val note: String?,
    val isManual: Boolean,
    /** 0 = biasa. LOAN (pinjaman/bayar hutang) & MOVE (pindah uang sendiri) tampil di daftar tapi tidak dihitung ke anggaran & ringkasan. */
    val transfer: Int = 0,
    /** Tempat uangnya, mis. "bni". Untuk pindah uang: asalnya, dan toAccount tujuannya. */
    val account: String? = null,
    val toAccount: String? = null,
    /** Pengirim kabar yang sudah masuk ke transaksi ini, mis. {bni, email, gopay}. */
    val seen: Set<String> = emptySet(),
) {
    val isLoan get() = transfer == LOAN
    val isMove get() = transfer == MOVE

    companion object {
        const val LOAN = 1
        const val MOVE = 2
    }
}

data class RawNotif(val id: Long, val sourceApp: String, val text: String, val receivedAt: Long)

data class BudgetUsage(
    val budgetId: Long,
    val month: String,
    val categoryId: Long?,
    val categoryName: String?,
    val limit: Long,
    val spent: Long,
) {
    val remaining get() = limit - spent
    val percent get() = Calc.percent(spent, limit)
}

data class Alert(val threshold: Int, val usage: BudgetUsage)

data class CategoryTotal(val categoryId: Long?, val name: String?, val total: Long, val previous: Long) {
    val diff get() = total - previous
    val diffPercent get() = Calc.diffPercent(total, previous)
}

data class Daily(val date: String, val totalIn: Long, val totalOut: Long, val count: Int, val largestOut: Tx?)

data class Monthly(
    val month: String,
    val totalIn: Long,
    val totalOut: Long,
    val previousTotalOut: Long,
    val categories: List<CategoryTotal>,
)

/** merged = kabar kedua yang melengkapi transaksi lama (tx = hasilnya). */
data class ProcessResult(val tx: Tx?, val duplicate: Boolean, val alerts: List<Alert>, val merged: Boolean = false)

private fun toTx(c: Cursor) = Tx(
    id = c.getLong(0), amount = c.getLong(1), type = c.getString(2), merchant = c.getString(3),
    categoryId = if (c.isNull(4)) null else c.getLong(4), categoryName = c.getString(5), occurredAt = c.getString(6),
    source = c.getString(7), note = c.getString(8), isManual = c.getInt(9) == 1, transfer = c.getInt(10),
    account = c.getString(11), toAccount = c.getString(12),
    seen = (c.getString(13) ?: c.getString(7)).orEmpty().split(",").filter { it.isNotEmpty() }.toSet(),
)

/** Database lokal SQLite. Logika sama dengan backend (lihat src/ di proyek backend). */
class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "catat.db", null, 3) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE, is_default INTEGER NOT NULL DEFAULT 0)")
        db.execSQL(
            """CREATE TABLE merchant_rules (id INTEGER PRIMARY KEY, keyword TEXT NOT NULL,
            category_id INTEGER NOT NULL REFERENCES categories(id) ON DELETE CASCADE,
            origin TEXT NOT NULL CHECK (origin IN ('default','learned')), updated_at TEXT NOT NULL, UNIQUE (keyword, origin))""",
        )
        db.execSQL(
            """CREATE TABLE transactions (id INTEGER PRIMARY KEY, amount INTEGER NOT NULL CHECK (amount > 0),
            type TEXT NOT NULL CHECK (type IN ('in','out')), merchant TEXT, category_id INTEGER REFERENCES categories(id),
            occurred_at TEXT NOT NULL, source TEXT, raw_hash TEXT UNIQUE, note TEXT, is_manual INTEGER NOT NULL DEFAULT 0,
            created_at TEXT NOT NULL, updated_at TEXT NOT NULL)""",
        )
        db.execSQL("CREATE INDEX idx_tx_occurred ON transactions(occurred_at)")
        db.execSQL(
            """CREATE TABLE raw_notifications (id INTEGER PRIMARY KEY, source_app TEXT NOT NULL, text TEXT NOT NULL,
            received_at INTEGER NOT NULL, parse_status TEXT NOT NULL CHECK (parse_status IN ('ok','failed','dismissed')),
            transaction_id INTEGER REFERENCES transactions(id) ON DELETE SET NULL)""",
        )
        db.execSQL(
            """CREATE TABLE budgets (id INTEGER PRIMARY KEY, month TEXT NOT NULL,
            category_id INTEGER REFERENCES categories(id) ON DELETE CASCADE, limit_amount INTEGER NOT NULL CHECK (limit_amount > 0),
            updated_at TEXT NOT NULL)""",
        )
        db.execSQL("CREATE UNIQUE INDEX idx_budget_month_cat ON budgets(month, IFNULL(category_id, 0))")
        db.execSQL(
            """CREATE TABLE budget_alerts (id INTEGER PRIMARY KEY, budget_id INTEGER NOT NULL REFERENCES budgets(id) ON DELETE CASCADE,
            threshold INTEGER NOT NULL, triggered_at TEXT NOT NULL, UNIQUE (budget_id, threshold))""",
        )

        createV2(db)
        createV3(db)

        val now = now()
        for (name in Categorizer.DEFAULT_CATEGORIES) {
            db.execSQL("INSERT INTO categories (name, is_default) VALUES (?, 1)", arrayOf(name))
        }
        for ((cat, keywords) in Categorizer.DEFAULT_RULES) {
            for (kw in keywords) {
                db.execSQL(
                    "INSERT OR IGNORE INTO merchant_rules (keyword, category_id, origin, updated_at) SELECT ?, id, 'default', ? FROM categories WHERE name = ?",
                    arrayOf(kw, now, cat),
                )
            }
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createV2(db)
        if (oldVersion < 3) { createV3(db); fillV3(db) }
    }

    /** v3: tempat uang per transaksi & aset, dan pindah uang (transfer = 2). */
    private fun createV3(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN account TEXT")
        db.execSQL("ALTER TABLE transactions ADD COLUMN to_account TEXT")
        db.execSQL("ALTER TABLE transactions ADD COLUMN seen TEXT")
        db.execSQL("ALTER TABLE assets ADD COLUMN account TEXT")
    }

    /** Isi kolom v3 dari data lama: tempat uang dari sumbernya, top-up lama jadi pindah uang, aset bernama bank/e-wallet dihubungkan. */
    private fun fillV3(db: SQLiteDatabase) {
        val known = Accounts.ALL.joinToString(",") { "'$it'" }
        db.execSQL("UPDATE transactions SET account = source WHERE source IN ($known)")
        db.execSQL("UPDATE transactions SET account = 'bni' WHERE source = 'email' AND id IN (SELECT transaction_id FROM raw_notifications WHERE text LIKE '%wondr%')")
        val rows = ArrayList<Pair<Tx, Parsed>>()
        db.rawQuery(
            """SELECT t.id, t.amount, t.type, t.merchant, t.category_id, NULL, t.occurred_at, t.source, t.note, t.is_manual, t.transfer, t.account, t.to_account, t.seen,
            r.source_app, r.text, r.received_at FROM transactions t JOIN raw_notifications r ON r.id = (SELECT MAX(id) FROM raw_notifications WHERE transaction_id = t.id)
            WHERE t.is_manual = 0 AND t.transfer = 0 ORDER BY t.occurred_at, t.id""", null,
        ).use { c -> while (c.moveToNext()) Parsers.parse(c.getString(14), c.getString(15), c.getLong(16))?.let { rows += toTx(c) to it } }
        val (changed, merged) = Moves.tidy(rows)
        for (t in changed) saveMove(db, t)
        for ((old, into) in merged) {
            db.execSQL("UPDATE raw_notifications SET transaction_id = ? WHERE transaction_id = ?", arrayOf(into, old))
            db.delete("transactions", "id = ?", arrayOf(old.toString()))
        }
        val taken = HashSet<String>()
        db.rawQuery("SELECT id, name FROM assets WHERE kind IN ('tabungan', 'ewallet') ORDER BY id", null).use { c ->
            while (c.moveToNext()) Accounts.find(c.getString(1))?.takeIf { taken.add(it) }?.let {
                db.execSQL("UPDATE assets SET account = ? WHERE id = ?", arrayOf(it, c.getLong(0)))
            }
        }
    }

    private fun saveMove(db: SQLiteDatabase, t: Tx) {
        db.execSQL(
            "UPDATE transactions SET transfer = ?, type = ?, category_id = ?, account = ?, to_account = ?, seen = ?, updated_at = ? WHERE id = ?",
            arrayOf(t.transfer, t.type, t.categoryId, t.account, t.toAccount, t.seen.joinToString(",").ifEmpty { null }, now(), t.id),
        )
    }

    /** v2: hutang/piutang, aset, dan penanda transaksi pinjaman. */
    private fun createV2(db: SQLiteDatabase) {
        val cols = db.rawQuery("PRAGMA table_info(transactions)", null).use { c -> generateSequence { if (c.moveToNext()) c.getString(1) else null }.toList() }
        if ("transfer" !in cols) db.execSQL("ALTER TABLE transactions ADD COLUMN transfer INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS debts (id INTEGER PRIMARY KEY, kind TEXT NOT NULL CHECK (kind IN ('hutang','piutang')),
            person TEXT NOT NULL, amount INTEGER NOT NULL CHECK (amount > 0), start_date TEXT NOT NULL, due_date TEXT, note TEXT,
            remind INTEGER NOT NULL DEFAULT 1, start_tx_id INTEGER REFERENCES transactions(id) ON DELETE SET NULL,
            created_at TEXT NOT NULL, updated_at TEXT NOT NULL)""",
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS debt_payments (id INTEGER PRIMARY KEY, debt_id INTEGER NOT NULL REFERENCES debts(id) ON DELETE CASCADE,
            amount INTEGER NOT NULL CHECK (amount > 0), paid_date TEXT NOT NULL,
            tx_id INTEGER REFERENCES transactions(id) ON DELETE SET NULL, created_at TEXT NOT NULL)""",
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS assets (id INTEGER PRIMARY KEY, kind TEXT NOT NULL, name TEXT NOT NULL,
            include_in_net INTEGER NOT NULL DEFAULT 1, remind INTEGER NOT NULL DEFAULT 1, created_at TEXT NOT NULL)""",
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS asset_values (id INTEGER PRIMARY KEY, asset_id INTEGER NOT NULL REFERENCES assets(id) ON DELETE CASCADE,
            value INTEGER NOT NULL CHECK (value >= 0), recorded_date TEXT NOT NULL, created_at TEXT NOT NULL)""",
        )
    }

    // ---------------- Kategori & aturan ----------------
    fun categories(): List<Category> = query("SELECT id, name FROM categories ORDER BY id") { Category(it.getLong(0), it.getString(1)) }

    fun categoryId(name: String): Long? = query("SELECT id FROM categories WHERE name = ?", name) { it.getLong(0) }.firstOrNull()

    private fun rules(): List<MerchantRule> =
        query("SELECT keyword, category_id, origin FROM merchant_rules") { MerchantRule(it.getString(0), it.getLong(1), it.getString(2)) }

    fun categorize(merchant: String?): Long? = Categorizer.pick(merchant, rules())?.categoryId ?: categoryId(Categorizer.FALLBACK)

    /** Pelajari koreksi: keyword = nama merchant ternormalisasi. */
    fun upsertLearned(merchant: String?, categoryId: Long) {
        val kw = Categorizer.normalize(merchant)
        if (kw.isEmpty()) return
        writableDatabase.execSQL(
            """INSERT INTO merchant_rules (keyword, category_id, origin, updated_at) VALUES (?, ?, 'learned', ?)
            ON CONFLICT(keyword, origin) DO UPDATE SET category_id = excluded.category_id, updated_at = excluded.updated_at""",
            arrayOf(kw, categoryId, now()),
        )
    }

    // ---------------- Notifikasi -> transaksi ----------------
    @Synchronized
    fun processNotification(pkg: String, text: String, receivedMs: Long, parsed: Parsed?): ProcessResult? {
        val db = writableDatabase
        if (parsed == null) {
            if (!Parsers.looksLikeMoney(text) || Sources.isPromo(text)) return null // bukan transaksi (promo/iklan)
            val already = query(
                "SELECT 1 FROM raw_notifications WHERE source_app = ? AND text = ? AND ABS(received_at - ?) < ?",
                pkg, text, receivedMs.toString(), DEDUP_WINDOW_MS.toString(),
            ) { 1 }.isNotEmpty()
            if (!already) {
                db.insert("raw_notifications", null, ContentValues().apply {
                    put("source_app", pkg); put("text", text); put("received_at", receivedMs); put("parse_status", "failed")
                })
                changed()
            }
            return ProcessResult(null, already, emptyList())
        }

        // Teks sama dalam 2 menit = notifikasi yang diperbarui/dikirim ulang. Lebih dari itu = transaksi baru.
        val bucket = receivedMs / DEDUP_WINDOW_MS
        val hash = rawHash(pkg, "$text|$bucket")
        val earlier = query("$TX_SELECT WHERE t.raw_hash = ?", rawHash(pkg, "$text|${bucket - 1}"), mapper = ::toTx).firstOrNull()
        if (earlier != null) return ProcessResult(earlier, true, emptyList())
        // Notifikasi yang sama pernah gagal dibaca: kalau sudah ditangani di "Perlu dicek" (dicatat/diabaikan), jangan dicatat lagi;
        // kalau masih menunggu, catat sekarang dan keluarkan dari antrean.
        val prior = query(
            "SELECT id, parse_status FROM raw_notifications WHERE source_app = ? AND text = ? AND parse_status != 'ok' AND ABS(received_at - ?) < ?",
            pkg, text, receivedMs.toString(), HANDLED_WINDOW_MS.toString(),
        ) { it.getLong(0) to it.getString(1) }
        if (prior.any { it.second != "failed" }) return ProcessResult(null, true, emptyList())
        // Satu transaksi bisa dikabarkan beberapa kali: app bank, email struknya, dan (untuk top-up) app e-wallet-nya.
        val twin = query(
            "$TX_SELECT WHERE t.amount = ? AND t.is_manual = 0 AND ABS(julianday(t.occurred_at) - julianday(?)) * 1440 < 16 ORDER BY t.occurred_at, t.id",
            parsed.amount.toString(), parsed.occurredAt, mapper = ::toTx,
        ).firstOrNull { Moves.same(it, parsed) }
        if (twin != null) {
            val full = Moves.merge(twin, parsed)
            saveMove(db, full)
            prior.forEach { db.delete("raw_notifications", "id = ?", arrayOf(it.first.toString())) }
            val alerts = if (full.isMove) addFee(full, parsed) else emptyList()
            changed()
            return ProcessResult(full, true, alerts, merged = full.copy(seen = twin.seen) != twin)
        }
        val ts = now()
        val values = ContentValues().apply {
            put("amount", parsed.amount); put("type", parsed.type); put("merchant", parsed.merchant)
            val (from, to) = parsed.sides
            put("category_id", if (parsed.move) null else categorize(parsed.merchant)); put("occurred_at", parsed.occurredAt)
            put("transfer", if (parsed.move) Tx.MOVE else 0)
            put("account", if (parsed.move) from else parsed.self); put("to_account", if (parsed.move) to else null)
            put("source", parsed.parser); put("raw_hash", hash); put("is_manual", 0); put("created_at", ts); put("updated_at", ts)
        }
        val inserted = db.insertWithOnConflict("transactions", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        val duplicate = inserted == -1L
        val tx = query("$TX_SELECT WHERE t.raw_hash = ?", hash, mapper = ::toTx).first()
        if (!duplicate) {
            prior.forEach { db.delete("raw_notifications", "id = ?", arrayOf(it.first.toString())) }
            db.insert("raw_notifications", null, ContentValues().apply {
                put("source_app", pkg); put("text", text); put("received_at", receivedMs); put("parse_status", "ok"); put("transaction_id", tx.id)
            })
        }
        val alerts = if (duplicate) emptyList() else if (tx.isMove) addFee(tx, parsed) else evaluateAlerts(tx)
        if (!duplicate) changed()
        return ProcessResult(tx, duplicate, alerts)
    }

    /** Biaya top-up tetap pengeluaran: dicatat terpisah, sekali per perpindahan. */
    private fun addFee(move: Tx, p: Parsed): List<Alert> {
        if (p.fee <= 0) return emptyList()
        val ts = now()
        val id = writableDatabase.insertWithOnConflict("transactions", null, ContentValues().apply {
            put("amount", p.fee); put("type", "out"); put("merchant", "Biaya top-up"); put("category_id", categorize("Biaya top-up"))
            put("occurred_at", move.occurredAt); put("source", p.parser); put("account", p.self); put("raw_hash", "fee|${move.id}")
            put("is_manual", 0); put("created_at", ts); put("updated_at", ts)
        }, SQLiteDatabase.CONFLICT_IGNORE)
        return if (id == -1L) emptyList() else evaluateAlerts(transaction(id)!!)
    }

    fun failedNotifications(): List<RawNotif> =
        query("SELECT id, source_app, text, received_at FROM raw_notifications WHERE parse_status = 'failed' ORDER BY received_at DESC LIMIT 50") {
            RawNotif(it.getLong(0), it.getString(1), it.getString(2), it.getLong(3))
        }.filterNot { Sources.isPromo(it.text) } // promo yang terlanjur tersimpan versi lama

    fun dismissFailed(id: Long, transactionId: Long? = null) {
        writableDatabase.execSQL("UPDATE raw_notifications SET parse_status = 'dismissed', transaction_id = ? WHERE id = ?", arrayOf(transactionId, id))
        changed()
    }

    /** Batalkan "abaikan": kembalikan ke antrean. */
    fun restoreFailed(ids: Collection<Long>) {
        for (id in ids) writableDatabase.execSQL("UPDATE raw_notifications SET parse_status = 'failed', transaction_id = NULL WHERE id = ?", arrayOf(id))
        changed()
    }

    /** Abaikan semua notifikasi gagal dari package ini; mengembalikan id-nya (untuk dibatalkan). */
    fun dismissFailedFrom(packages: Set<String>): List<Long> {
        val ids = failedNotifications().filter { it.sourceApp in packages }.map { it.id }
        for (id in ids) writableDatabase.execSQL("UPDATE raw_notifications SET parse_status = 'dismissed' WHERE id = ?", arrayOf(id))
        if (ids.isNotEmpty()) changed()
        return ids
    }

    fun rawTextFor(txId: Long): String? =
        query("SELECT text FROM raw_notifications WHERE transaction_id = ? ORDER BY id DESC LIMIT 1", txId.toString()) { it.getString(0) }.firstOrNull()

    /** filter: semua | keluar | masuk | pindah | manual. q mencari merchant, catatan, kategori, atau tempat uang. */
    fun searchTransactions(month: String, q: String, filter: String): List<Tx> {
        val where = StringBuilder("WHERE substr(t.occurred_at, 1, 7) = ?")
        val args = arrayListOf(month)
        when (filter) {
            "keluar" -> where.append(" AND t.type = 'out' AND t.transfer != ${Tx.MOVE}")
            "masuk" -> where.append(" AND t.type = 'in' AND t.transfer != ${Tx.MOVE}")
            "pindah" -> where.append(" AND t.transfer = ${Tx.MOVE}")
            "manual" -> where.append(" AND t.is_manual = 1")
        }
        if (q.isNotBlank()) {
            where.append(" AND (t.merchant LIKE ? OR t.note LIKE ? OR c.name LIKE ? OR t.account LIKE ? OR t.to_account LIKE ?)")
            repeat(5) { args += "%${q.trim()}%" }
        }
        return query("$TX_SELECT $where ORDER BY t.occurred_at DESC, t.id DESC LIMIT 500", *args.toTypedArray(), mapper = ::toTx)
    }

    fun transactionsOn(date: String): List<Tx> =
        query("$TX_SELECT WHERE substr(t.occurred_at, 1, 10) = ? ORDER BY t.occurred_at DESC, t.id DESC", date, mapper = ::toTx)

    /** Tanggal -> [keluar, masuk] untuk satu bulan. */
    fun dailyTotals(month: String): Map<Int, LongArray> =
        query(
            """SELECT CAST(substr(occurred_at, 9, 2) AS INTEGER), COALESCE(SUM(CASE WHEN type='out' THEN amount END),0),
            COALESCE(SUM(CASE WHEN type='in' THEN amount END),0) FROM transactions WHERE transfer = 0 AND substr(occurred_at, 1, 7) = ? GROUP BY 1""",
            month,
        ) { it.getInt(0) to longArrayOf(it.getLong(1), it.getLong(2)) }.toMap()

    /** Merchant pengeluaran yang paling sering, dengan kategori terakhirnya. */
    fun topMerchants(limit: Int): List<Pair<String, Long?>> =
        query(
            """SELECT t.merchant, (SELECT t2.category_id FROM transactions t2 WHERE t2.merchant = t.merchant ORDER BY t2.id DESC LIMIT 1)
            FROM transactions t WHERE t.merchant IS NOT NULL AND t.type = 'out' AND t.transfer = 0 GROUP BY t.merchant ORDER BY COUNT(*) DESC, MAX(t.id) DESC LIMIT $limit""",
        ) { it.getString(0) to (if (it.isNull(1)) null else it.getLong(1)) }

    /** Aturan hasil koreksi user: (id, keyword, nama kategori). */
    fun learnedRules(): List<Triple<Long, String, String>> =
        query(
            "SELECT r.id, r.keyword, c.name FROM merchant_rules r JOIN categories c ON c.id = r.category_id WHERE r.origin = 'learned' ORDER BY r.updated_at DESC",
        ) { Triple(it.getLong(0), it.getString(1), it.getString(2)) }

    fun deleteRule(id: Long) {
        writableDatabase.delete("merchant_rules", "id = ?", arrayOf(id.toString()))
        changed()
    }

    // ---------------- Transaksi ----------------
    fun transactions(month: String, limit: Int = 200): List<Tx> =
        query("$TX_SELECT WHERE substr(t.occurred_at, 1, 7) = ? ORDER BY t.occurred_at DESC, t.id DESC LIMIT $limit", month, mapper = ::toTx)

    fun transaction(id: Long): Tx? = query("$TX_SELECT WHERE t.id = ?", id.toString(), mapper = ::toTx).firstOrNull()

    /** Ubah transaksi. Kategori berubah -> aturan learned untuk merchant yang sama. categoryId null = tidak diubah (pinjaman/pindah uang). */
    @Synchronized
    fun updateTransaction(id: Long, categoryId: Long?, amount: Long, note: String?, account: String?, toAccount: String?): List<Alert> {
        val before = transaction(id) ?: return emptyList()
        writableDatabase.execSQL(
            "UPDATE transactions SET category_id = ?, amount = ?, note = ?, account = ?, to_account = ?, updated_at = ? WHERE id = ?",
            arrayOf(categoryId ?: before.categoryId, amount, note?.ifBlank { null }, account, toAccount, now(), id),
        )
        if (categoryId != null && before.categoryId != categoryId) upsertLearned(before.merchant, categoryId)
        changed()
        return transaction(id)?.let { evaluateAlerts(it) } ?: emptyList()
    }

    /** Tandai sebagai pindah uang, atau balikkan jadi pengeluaran/pemasukan biasa. */
    fun setMove(id: Long, on: Boolean) {
        val t = transaction(id) ?: return
        val (from, to) = Moves.sides(t)
        saveMove(writableDatabase, if (on) Moves.asMove(t, from, to) else t.copy(transfer = 0, categoryId = categorize(t.merchant), account = if (t.type == "out") from ?: to else to ?: from, toAccount = null))
        changed()
    }

    /** Batalkan perubahan jenis: kembalikan persis seperti semula. */
    fun restoreKind(t: Tx) {
        saveMove(writableDatabase, t)
        changed()
    }

    fun deleteTransaction(id: Long) {
        writableDatabase.delete("transactions", "id = ?", arrayOf(id.toString()))
        changed()
    }

    @Synchronized
    fun addManual(
        amount: Long, type: String, merchant: String?, categoryId: Long?, occurredMs: Long, note: String?, source: String = "manual",
        transfer: Int = 0, account: String? = null, toAccount: String? = null,
    ): Pair<Tx, List<Alert>> {
        val ts = now()
        val id = writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("amount", amount); put("type", type); put("merchant", merchant?.ifBlank { null })
            put("category_id", if (transfer != 0) null else categoryId ?: categorize(merchant)); put("occurred_at", Parsers.toLocalIso(occurredMs))
            put("transfer", transfer); put("account", account); put("to_account", toAccount)
            put("source", source); put("note", note?.ifBlank { null }); put("is_manual", if (source == "manual") 1 else 0)
            put("created_at", ts); put("updated_at", ts)
        })
        changed()
        val tx = transaction(id)!!
        return tx to evaluateAlerts(tx)
    }

    // ---------------- Anggaran ----------------
    fun upsertBudget(month: String, categoryId: Long?, limit: Long) {
        val db = writableDatabase
        val existing = query("SELECT id FROM budgets WHERE month = ? AND IFNULL(category_id, 0) = ?", month, (categoryId ?: 0).toString()) { it.getLong(0) }.firstOrNull()
        if (existing != null) {
            db.execSQL("UPDATE budgets SET limit_amount = ?, updated_at = ? WHERE id = ?", arrayOf(limit, now(), existing))
        } else {
            db.execSQL("INSERT INTO budgets (month, category_id, limit_amount, updated_at) VALUES (?, ?, ?, ?)", arrayOf(month, categoryId, limit, now()))
        }
        changed()
    }

    fun deleteBudget(id: Long) {
        writableDatabase.delete("budgets", "id = ?", arrayOf(id.toString()))
        changed()
    }

    private fun spent(month: String, categoryId: Long?): Long {
        val sql = "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 'out' AND transfer = 0 AND substr(occurred_at, 1, 7) = ?" +
            if (categoryId == null) "" else " AND category_id = ?"
        val args = if (categoryId == null) arrayOf(month) else arrayOf(month, categoryId.toString())
        return query(sql, *args) { it.getLong(0) }.first()
    }

    /** Anggaran bulan ini; total (category_id null) di urutan pertama. */
    fun budgetUsage(month: String): List<BudgetUsage> =
        query(
            """SELECT b.id, b.category_id, c.name, b.limit_amount FROM budgets b LEFT JOIN categories c ON c.id = b.category_id
            WHERE b.month = ? ORDER BY b.category_id IS NOT NULL, c.name""",
            month,
        ) { Triple(it.getLong(0), if (it.isNull(1)) null else it.getLong(1), it.getString(2)) to it.getLong(3) }
            .map { (t, limit) -> BudgetUsage(t.first, month, t.second, t.third, limit, spent(month, t.second)) }

    /** Catat alert untuk ambang yang baru terlewati. Mengembalikan alert baru saja. */
    private fun evaluateAlerts(tx: Tx): List<Alert> {
        if (tx.type != "out" || tx.transfer != 0) return emptyList()
        val month = tx.occurredAt.take(7)
        val created = mutableListOf<Alert>()
        for (u in budgetUsage(month).filter { it.categoryId == null || it.categoryId == tx.categoryId }) {
            for (threshold in Calc.crossed(u.percent)) {
                val id = writableDatabase.insertWithOnConflict("budget_alerts", null, ContentValues().apply {
                    put("budget_id", u.budgetId); put("threshold", threshold); put("triggered_at", now())
                }, SQLiteDatabase.CONFLICT_IGNORE)
                if (id != -1L) created += Alert(threshold, u)
            }
        }
        return created
    }

    // ---------------- Ringkasan ----------------
    fun daily(date: String): Daily {
        val (tin, tout, count) = query(
            """SELECT COALESCE(SUM(CASE WHEN type='in' THEN amount END),0), COALESCE(SUM(CASE WHEN type='out' THEN amount END),0), COUNT(*)
            FROM transactions WHERE transfer = 0 AND substr(occurred_at, 1, 10) = ?""",
            date,
        ) { Triple(it.getLong(0), it.getLong(1), it.getInt(2)) }.first()
        val largest = query("$TX_SELECT WHERE t.type = 'out' AND t.transfer = 0 AND substr(t.occurred_at, 1, 10) = ? ORDER BY t.amount DESC, t.id LIMIT 1", date, mapper = ::toTx).firstOrNull()
        return Daily(date, tin, tout, count, largest)
    }

    private fun categoryTotals(month: String): List<Triple<Long?, String?, Long>> =
        query(
            """SELECT t.category_id, c.name, SUM(t.amount) FROM transactions t LEFT JOIN categories c ON c.id = t.category_id
            WHERE t.type = 'out' AND t.transfer = 0 AND substr(t.occurred_at, 1, 7) = ? GROUP BY t.category_id""",
            month,
        ) { Triple(if (it.isNull(0)) null else it.getLong(0), it.getString(1), it.getLong(2)) }

    fun monthly(month: String): Monthly {
        val prevMonth = Calc.previousMonth(month)
        val totals = { m: String ->
            query("SELECT COALESCE(SUM(CASE WHEN type='in' THEN amount END),0), COALESCE(SUM(CASE WHEN type='out' THEN amount END),0) FROM transactions WHERE transfer = 0 AND substr(occurred_at,1,7) = ?", m) {
                it.getLong(0) to it.getLong(1)
            }.first()
        }
        val cur = categoryTotals(month)
        val prev = categoryTotals(prevMonth)
        val names = (cur + prev).associate { it.first to it.second }
        val cats = names.map { (id, name) ->
            CategoryTotal(id, name, cur.firstOrNull { it.first == id }?.third ?: 0, prev.firstOrNull { it.first == id }?.third ?: 0)
        }.sortedWith(compareByDescending<CategoryTotal> { it.total }.thenBy { it.previous })
        val (tin, tout) = totals(month)
        return Monthly(month, tin, tout, totals(prevMonth).second, cats)
    }

    // ---------------- Ekspor ----------------
    fun exportCsv(): String {
        val cols = listOf("id", "occurred_at", "type", "amount", "merchant", "category", "source", "note", "is_manual", "is_loan", "is_move", "account", "to_account")
        val sb = StringBuilder(cols.joinToString(",")).append("\r\n")
        for (t in query("$TX_SELECT ORDER BY t.occurred_at, t.id", mapper = ::toTx)) {
            val row = listOf(t.id, t.occurredAt, t.type, t.amount, t.merchant, t.categoryName, t.source, t.note, if (t.isManual) 1 else 0, if (t.isLoan) 1 else 0, if (t.isMove) 1 else 0, t.account, t.toAccount)
            sb.append(row.joinToString(",") { Calc.csv(it) }).append("\r\n")
        }
        return sb.toString()
    }

    // ---------------- Hutang & piutang ----------------
    fun debts(): List<Debt> {
        val pays = query("SELECT id, debt_id, amount, paid_date, tx_id FROM debt_payments ORDER BY paid_date, id") {
            Payment(it.getLong(0), it.getLong(1), it.getLong(2), it.getString(3), if (it.isNull(4)) null else it.getLong(4))
        }.groupBy { it.debtId }
        return query("SELECT id, kind, person, amount, start_date, due_date, note, remind, start_tx_id FROM debts ORDER BY id DESC") {
            val id = it.getLong(0)
            Debt(id, it.getString(1), it.getString(2), it.getLong(3), it.getString(4), it.getString(5), it.getString(6),
                it.getInt(7) == 1, if (it.isNull(8)) null else it.getLong(8), pays[id].orEmpty())
        }
    }

    fun debt(id: Long): Debt? = debts().firstOrNull { it.id == id }

    fun debtPeople(): List<String> = query("SELECT person FROM debts GROUP BY person ORDER BY MAX(id) DESC LIMIT 8") { it.getString(0) }

    /** Simpan pinjaman baru; recordTx = catat uang masuk/keluar sebagai transaksi pinjaman. */
    @Synchronized
    fun addDebt(kind: String, person: String, amount: Long, dueDate: String?, note: String?, recordTx: Boolean): Long {
        val ts = now()
        val txId = if (recordTx) addManual(
            amount, if (kind == "hutang") "in" else "out", if (kind == "hutang") "Pinjam dari $person" else "Pinjamkan ke $person",
            null, System.currentTimeMillis(), note, transfer = Tx.LOAN,
        ).first.id else null
        val id = writableDatabase.insertOrThrow("debts", null, ContentValues().apply {
            put("kind", kind); put("person", person.trim()); put("amount", amount); put("start_date", java.time.LocalDate.now().toString())
            put("due_date", dueDate); put("note", note?.ifBlank { null }); put("remind", 1); put("start_tx_id", txId)
            put("created_at", ts); put("updated_at", ts)
        })
        changed()
        return id
    }

    fun updateDebt(id: Long, kind: String, person: String, amount: Long, dueDate: String?, note: String?) {
        writableDatabase.execSQL(
            "UPDATE debts SET kind = ?, person = ?, amount = ?, due_date = ?, note = ?, updated_at = ? WHERE id = ?",
            arrayOf(kind, person.trim(), amount, dueDate, note?.ifBlank { null }, now(), id),
        )
        changed()
    }

    fun setDebtRemind(id: Long, on: Boolean) {
        writableDatabase.execSQL("UPDATE debts SET remind = ? WHERE id = ?", arrayOf(if (on) 1 else 0, id))
        changed()
    }

    /** Catat pembayaran/cicilan; mengembalikan id pembayaran. */
    @Synchronized
    fun addPayment(debtId: Long, amount: Long, recordTx: Boolean): Long {
        val d = debt(debtId) ?: error("pinjaman tidak ada")
        val txId = if (recordTx) addManual(
            amount, if (d.isHutang) "out" else "in", if (d.isHutang) "Bayar hutang ke ${d.person}" else "Terima cicilan dari ${d.person}",
            null, System.currentTimeMillis(), null, transfer = Tx.LOAN,
        ).first.id else null
        val id = writableDatabase.insertOrThrow("debt_payments", null, ContentValues().apply {
            put("debt_id", debtId); put("amount", amount); put("paid_date", java.time.LocalDate.now().toString()); put("tx_id", txId); put("created_at", now())
        })
        changed()
        return id
    }

    @Synchronized
    fun deletePayment(id: Long) {
        val txId = query("SELECT tx_id FROM debt_payments WHERE id = ?", id.toString()) { if (it.isNull(0)) null else it.getLong(0) }.firstOrNull()
        writableDatabase.delete("debt_payments", "id = ?", arrayOf(id.toString()))
        txId?.let { writableDatabase.delete("transactions", "id = ?", arrayOf(it.toString())) }
        changed()
    }

    /** Hapus pinjaman beserta transaksi pinjaman yang dibuatnya. */
    @Synchronized
    fun deleteDebt(id: Long) {
        val d = debt(id) ?: return
        val txIds = d.payments.mapNotNull { it.txId } + listOfNotNull(d.startTxId)
        writableDatabase.delete("debts", "id = ?", arrayOf(id.toString()))
        for (t in txIds) writableDatabase.delete("transactions", "id = ?", arrayOf(t.toString()))
        changed()
    }

    // ---------------- Aset ----------------
    fun assets(): List<Asset> {
        val vals = query("SELECT id, asset_id, value, recorded_date, created_at FROM asset_values ORDER BY recorded_date, id") {
            AssetValue(it.getLong(0), it.getLong(1), it.getLong(2), it.getString(3), Instant.parse(it.getString(4)).toEpochMilli())
        }.groupBy { it.assetId }
        val flows = flows()
        return query("SELECT id, kind, name, include_in_net, remind, account FROM assets ORDER BY id") {
            val id = it.getLong(0)
            val account = it.getString(5)
            Asset(id, it.getString(1), it.getString(2), it.getInt(3) == 1, it.getInt(4) == 1, vals[id].orEmpty(), account, flows[account].orEmpty())
        }.sortedByDescending { it.value }
    }

    /** Uang masuk/keluar per tempat uang. Pindah uang mengurangi asalnya dan menambah tujuannya. */
    private fun flows(): Map<String?, List<Flow>> =
        query("$TX_SELECT WHERE t.account IS NOT NULL OR t.to_account IS NOT NULL", mapper = ::toTx).flatMap { t ->
            val (from, to) = Moves.sides(t)
            val at = java.time.OffsetDateTime.parse(t.occurredAt).toInstant().toEpochMilli()
            listOfNotNull(from?.let { it to Flow(t.occurredAt.take(10), at, -t.amount) }, to?.let { it to Flow(t.occurredAt.take(10), at, t.amount) })
        }.groupBy({ it.first }, { it.second })

    /** Tempat uang yang muncul di transaksi, yang paling sering dulu. */
    fun usedAccounts(): List<String> =
        query("SELECT a FROM (SELECT account AS a FROM transactions UNION ALL SELECT to_account FROM transactions) WHERE a IS NOT NULL GROUP BY a ORDER BY COUNT(*) DESC") { it.getString(0) }

    fun accountTransactions(account: String, limit: Int): List<Tx> =
        query("$TX_SELECT WHERE t.account = ? OR t.to_account = ? ORDER BY t.occurred_at DESC, t.id DESC LIMIT $limit", account, account, mapper = ::toTx)

    fun asset(id: Long): Asset? = assets().firstOrNull { it.id == id }

    fun addAsset(kind: String, name: String, value: Long, account: String?): Long {
        val id = writableDatabase.insertOrThrow("assets", null, ContentValues().apply {
            put("kind", kind); put("name", name.trim()); put("account", account); put("created_at", now())
        })
        addAssetValue(id, value)
        return id
    }

    fun updateAsset(id: Long, kind: String, name: String, account: String?) {
        writableDatabase.execSQL("UPDATE assets SET kind = ?, name = ?, account = ? WHERE id = ?", arrayOf(kind, name.trim(), account, id))
        changed()
    }

    fun setAssetFlags(id: Long, include: Boolean, remind: Boolean) {
        writableDatabase.execSQL("UPDATE assets SET include_in_net = ?, remind = ? WHERE id = ?", arrayOf(if (include) 1 else 0, if (remind) 1 else 0, id))
        changed()
    }

    /** Catat nilai hari ini; mengembalikan id baris (untuk dibatalkan). */
    fun addAssetValue(assetId: Long, value: Long): Long {
        val id = writableDatabase.insertOrThrow("asset_values", null, ContentValues().apply {
            put("asset_id", assetId); put("value", value); put("recorded_date", java.time.LocalDate.now().toString()); put("created_at", now())
        })
        changed()
        return id
    }

    fun deleteAssetValue(id: Long) {
        writableDatabase.delete("asset_values", "id = ?", arrayOf(id.toString()))
        changed()
    }

    fun deleteAsset(id: Long) {
        writableDatabase.delete("assets", "id = ?", arrayOf(id.toString()))
        changed()
    }

    // ---------------- Util ----------------
    private fun <T> query(sql: String, vararg args: String, mapper: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, args).use { c ->
            val out = ArrayList<T>(c.count)
            while (c.moveToNext()) out += mapper(c)
            out
        }

    companion object {
        private const val TX_SELECT =
            "SELECT t.id, t.amount, t.type, t.merchant, t.category_id, c.name, t.occurred_at, t.source, t.note, t.is_manual, t.transfer, t.account, t.to_account, t.seen FROM transactions t LEFT JOIN categories c ON c.id = t.category_id"

        @Volatile private var instance: Db? = null
        fun get(ctx: Context): Db = instance ?: synchronized(this) { instance ?: Db(ctx.applicationContext).also { instance = it } }

        /** Dipanggil (di main thread) setiap data berubah, untuk refresh UI. */
        @Volatile var onChange: (() -> Unit)? = null
        private val main by lazy { Handler(Looper.getMainLooper()) }
        private fun changed() {
            main.post { onChange?.invoke() }
        }

        fun now(): String = Instant.now().toString()

        const val DEDUP_WINDOW_MS = 120_000L
        /** Jendela untuk mengenali notifikasi lama yang sudah ditangani di "Perlu dicek" (waktu versi lama bisa sedikit beda). */
        const val HANDLED_WINDOW_MS = 3_600_000L

        fun rawHash(source: String, text: String): String {
            val norm = "${source.trim().lowercase()}|${text.lowercase().replace(Regex("\\s+"), " ").trim()}"
            return MessageDigest.getInstance("SHA-256").digest(norm.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }
}
