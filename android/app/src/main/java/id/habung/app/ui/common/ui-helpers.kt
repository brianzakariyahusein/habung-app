package id.habung.app.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import id.habung.app.ui.components.FormDialog
import id.habung.app.ui.components.FormField
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Shared UI helpers for the test console. Visual tokens live in res/values and
 * res/drawable; pages/components only call these helpers for async + formatting.
 */
object Ui {
    private val executor = Executors.newFixedThreadPool(4)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun background(work: () -> Unit) {
        executor.execute(work)
    }

    fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    fun runBackground(work: () -> Unit, onMain: () -> Unit) {
        executor.execute {
            try {
                work()
            } catch (_: Exception) {
                // Callers render their own ApiResult; unhandled errors still unlock the UI.
            } finally {
                mainHandler.post(onMain)
            }
        }
    }

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun idr(value: Long): String = "Rp" + "%,d".format(value).replace(',', '.')

    fun form(
        context: Context,
        title: String,
        fields: List<FormField>,
        submitLabel: String = "Kirim",
        onSubmit: (Map<String, String>) -> Unit,
    ) = FormDialog.show(context, title, fields, submitLabel, onSubmit)

    fun showMessage(context: Context, title: String, message: String) {
        showPretty(context, title, message)
    }

    fun showPretty(context: Context, title: String, text: String) {
        Kit(context).alert(title, text)
    }

    fun loadInto(
        output: TextView,
        api: ApiClient,
        method: String,
        path: String,
        body: JSONObject? = null,
        query: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null,
        render: (ApiResult) -> String,
    ) {
        output.text = "Memuat..."
        background {
            val result = api.request(
                method,
                path,
                body,
                idempotencyKey = idempotencyKey,
                query = query,
            )
            post {
                output.text = if (result.ok) {
                    try {
                        render(result)
                    } catch (error: Exception) {
                        "Gagal membaca respons: ${error.message}\n\n${result.pretty()}"
                    }
                } else {
                    result.errorSummary() + "\n\n" + result.pretty()
                }
            }
        }
    }

    fun loadChoiceOptions(
        api: ApiClient,
        path: String,
        query: Map<String, String> = emptyMap(),
        nestedData: Boolean = false,
        label: (JSONObject) -> String,
        onLoaded: (List<Pair<String, String>>) -> Unit,
        onError: (String) -> Unit,
    ) {
        background {
            val result = api.request("GET", path, query = query)
            post {
                if (!result.ok) {
                    onError(result.errorSummary())
                    return@post
                }
                val options = try {
                    val array = if (nestedData) result.jsonObject().optJSONArray("data") else result.jsonArray()
                    val items = array ?: JSONArray()
                    (0 until items.length()).mapNotNull { index ->
                        val item = items.optJSONObject(index) ?: return@mapNotNull null
                        val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        Pair(id, label(item))
                    }
                } catch (_: Exception) {
                    emptyList()
                }
                onLoaded(options)
            }
        }
    }

    fun parseIdNameList(result: ApiResult, field: String): List<Pair<String, String>> {
        if (!result.ok) return emptyList()
        return try {
            val array = result.jsonArray()
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                var label = item.optString(field).ifBlank { id }
                val detail = when {
                    item.has("currentBalanceMinor") -> " (${Ui.idr(item.optLong("currentBalanceMinor"))})"
                    item.has("institutionCode") && item.optString("institutionCode").isNotBlank() ->
                        " [${item.optString("institutionCode")}]"
                    else -> ""
                }
                if (!detail.isBlank() && !label.contains(detail.trim())) label += detail
                Pair(id, label)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun stringSet(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        return (0 until array.length()).mapNotNull { index ->
            array.optString(index).takeIf { it.isNotBlank() }
        }.toSet()
    }

    // ---------- formatting helpers for the redesigned UI ----------

    /** Date pattern chosen in Profile > Pengaturan aplikasi (default "DD MMM YYYY"). */
    @Volatile
    var dateStyle: String = "dd MMM yyyy"

    val MONTHS_FULL = arrayOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )

    fun parseDate(value: String?): LocalDate? {
        if (value.isNullOrBlank()) return null
        return try {
            val head = value.take(10)
            if (head.length == 10 && head[4] == '-' && head[7] == '-') LocalDate.parse(head) else null
        } catch (_: Exception) {
            null
        }
    }

    fun formatDate(value: String?, pattern: String = dateStyle): String {
        val date = parseDate(value) ?: return "-"
        return formatDate(date, pattern)
    }

    fun formatDate(date: LocalDate, pattern: String = dateStyle): String =
        date.format(DateTimeFormatter.ofPattern(pattern, Locale("id", "ID")))

    /** Compact transaction timestamp used as the per-row sub-header: "DDMMYYYY, HH:mm:ss". */
    fun formatDateTimeCompact(value: String?): String {
        if (value.isNullOrBlank()) return ""
        val formatter = DateTimeFormatter.ofPattern("ddMMyyyy, HH:mm:ss", Locale.US)
        return try {
            Instant.parse(value).atZone(ZoneId.systemDefault()).format(formatter)
        } catch (_: Exception) {
            try {
                java.time.OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).format(formatter)
            } catch (_: Exception) {
                try {
                    java.time.LocalDateTime.parse(value.take(19)).format(formatter)
                } catch (_: Exception) {
                    value
                }
            }
        }
    }

    /** Full Indonesian date, e.g. "21 Desember 2026". */
    fun formatDateFull(date: LocalDate): String = formatDate(date, "dd MMMM yyyy")

    fun today(): LocalDate = LocalDate.now()

    /** ISO-8601 instant for a date at the current local time (occurredAt fields). */
    fun isoForDate(date: LocalDate): String =
        date.atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toString()

    /** ISO-8601 instant for an explicit local date + time (hour, minute and second). */
    fun isoForDateTime(date: LocalDate, time: LocalTime): String =
        date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toString()

    /** ISO-8601 offset start/end boundaries used by GET /transactions from/to filters. */
    fun startOfDayIso(date: LocalDate): String =
        date.atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    fun endOfMonthIso(date: LocalDate): String =
        date.withDayOfMonth(date.lengthOfMonth()).atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toOffsetDateTime()
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    fun nowIso(): String = Instant.now().toString()

    fun signedIdr(value: Long, plus: Boolean = value > 0): String {
        val sign = when {
            value < 0 -> "-"
            plus -> "+"
            else -> ""
        }
        return sign + idr(Math.abs(value))
    }

    /** Compact rupiah for tight spaces: 1500000000 -> "Rp1,50 M", 1250000 -> "Rp1,25 jt". */
    fun idrCompact(value: Long): String {
        val abs = Math.abs(value)
        return when {
            abs >= 1_000_000_000_000L -> "Rp" + "%.2f".format(Locale("id", "ID"), value / 1e12).replace('.', ',') + " T"
            abs >= 1_000_000_000L -> "Rp" + "%.2f".format(Locale("id", "ID"), value / 1e9).replace('.', ',') + " M"
            abs >= 1_000_000L -> "Rp" + "%.2f".format(Locale("id", "ID"), value / 1e6).replace('.', ',') + " jt"
            else -> idr(value)
        }
    }

    fun percent(value: Double): String = String.format(Locale("id", "ID"), "%.0f%%", value)

    fun percentDecimal(value: Double): String =
        String.format(Locale("id", "ID"), "%+.2f%%", value).replace('.', ',')

    fun doublePercent(value: Double): String =
        ("%.2f".format(Locale("id", "ID"), value).replace('.', ',')).trimEnd('0').trimEnd(',') + "%"

    fun optString(obj: JSONObject?, key: String): String {
        val v = obj?.opt(key)
        return if (v == null || v == JSONObject.NULL) "" else v.toString()
    }

    fun trimZeros(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "0"
        if (v == Math.floor(v)) return v.toLong().toString()
        return java.lang.String.format(java.util.Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
    }
}

/**
 * Scroll-progress carousel indicator: a rounded dot/thumb that stretches according to how much
 * of the carousel is visible and slides as the user scrolls horizontally.
 */
class CarouselIndicatorView(context: Context) : View(context) {
    var scrollFraction: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    var visibleFraction: Float = 0.5f
        set(value) {
            field = value.coerceIn(0.08f, 1f)
            invalidate()
        }
    var trackColor: Int = Color.parseColor("#DCE7DE")
    var thumbColor: Int = Color.parseColor("#082E25")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = h / 2f
        paint.color = trackColor
        canvas.drawRoundRect(RectF(0f, 0f, w, h), r, r, paint)
        val minThumb = h * 2.2f
        val thumbW = (w * visibleFraction).coerceAtLeast(minThumb).coerceAtMost(w)
        val maxOffset = (w - thumbW).coerceAtLeast(0f)
        val left = maxOffset * scrollFraction
        rect.set(left, 0f, left + thumbW, h)
        paint.color = thumbColor
        canvas.drawRoundRect(rect, r, r, paint)
    }
}
