package com.newmitra.electric

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : Activity() {
    companion object {
        private const val C_PRIMARY = 0xFF123B32.toInt()
        private const val C_PRIMARY_DARK = 0xFF0C2C24.toInt()
        private const val C_ACCENT = 0xFF13795B.toInt()
        private const val C_MINT = 0xFFE6F2EC.toInt()
        private const val C_MINT_PRESSED = 0xFFD3E8DD.toInt()
        private const val C_BG = 0xFFF2F6F3.toInt()
        private const val C_FIELD_BG = 0xFFF8FAF9.toInt()
        private const val C_CARD = 0xFFFFFFFF.toInt()
        private const val C_TEXT = 0xFF1B2A25.toInt()
        private const val C_MUTED = 0xFF687A72.toInt()
        private const val C_LINE = 0xFFD9E4DD.toInt()
        private const val C_WHITE = 0xFFFFFFFF.toInt()
        private const val C_SUBTLE_WHITE = 0xFFB9D5C9.toInt()
        private const val C_AMBER_BG = 0xFFFEF2DC.toInt()
        private const val C_AMBER = 0xFF915700.toInt()
    }

    private enum class ButtonStyle { PRIMARY, SECONDARY, OUTLINE, GHOST }

    private val prefs by lazy { getSharedPreferences("billing", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private lateinit var customer: EditText
    private lateinit var phone: EditText
    private lateinit var discount: EditText
    private lateinit var gstRate: EditText
    private lateinit var itemsBox: LinearLayout
    private lateinit var gstSection: LinearLayout
    private lateinit var nonGstChip: TextView
    private lateinit var gstChip: TextView
    private lateinit var subtotalValue: TextView
    private lateinit var discountValue: TextView
    private lateinit var gstValue: TextView
    private lateinit var gstRow: LinearLayout
    private lateinit var grandTotalValue: TextView
    private lateinit var savedListBox: LinearLayout

    private val rows = mutableListOf<ItemRow>()
    private var billTypeIndex = 0
    private var billUiReady = false
    private var lastInvoice = ""
    private var currentDate = ""
    private var currentScreen = "home"

    // Form state kept so "Back to edit" from preview never discards entered data.
    private var formCustomer = ""
    private var formPhone = ""
    private var formDiscount = ""
    private var formGstRate = "18"
    private var formType = 0
    private var formItems = mutableListOf(Triple("", "1", ""))

    data class ItemRow(
        val container: LinearLayout,
        val badge: TextView,
        val name: EditText,
        val qty: EditText,
        val price: EditText,
        val amount: TextView,
        val remove: TextView
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    override fun onBackPressed() {
        when (currentScreen) {
            "preview" -> showBill(restore = true)
            "saved_invoice" -> showSaved()
            "bill", "saved" -> showHome()
            else -> super.onBackPressed()
        }
    }

    // ---------- Design system helpers ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun lp(
        w: Int = ViewGroup.LayoutParams.MATCH_PARENT,
        h: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
        top: Int = 0, bottom: Int = 0, left: Int = 0, right: Int = 0,
        weight: Float = 0f, gravity: Int = -1
    ): LinearLayout.LayoutParams = LinearLayout.LayoutParams(w, h, weight).apply {
        setMargins(dp(left), dp(top), dp(right), dp(bottom))
        if (gravity != -1) this.gravity = gravity
    }

    private fun rounded(bg: Int, stroke: Int? = null, strokePx: Int = 1, radius: Int = 12): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radius).toFloat()
            setColor(bg)
            if (stroke != null) setStroke(dp(strokePx), stroke)
        }

    private fun pressable(normal: Int, pressed: Int, stroke: Int? = null, radius: Int = 12): Drawable =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), rounded(pressed, stroke, 1, radius))
            addState(intArrayOf(), rounded(normal, stroke, 1, radius))
        }

    private fun text(
        s: String, size: Float = 14f, bold: Boolean = false,
        color: Int = C_TEXT, gravity: Int = -1
    ): TextView = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        if (gravity != -1) this.gravity = gravity
        setPadding(0, dp(3), 0, dp(3))
    }

    private fun label(s: String): TextView = text(s, 12f, true, C_MUTED).apply {
        setPadding(0, 0, 0, dp(8))
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(C_LINE)
        minimumHeight = dp(1)
    }

    private fun card(padding: Int = 16, bg: Int = C_CARD, stroke: Int? = C_LINE): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(bg, stroke, 1, 14)
            setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
            if (bg == C_CARD) elevation = dp(2).toFloat()
        }

    private fun field(hint: String, number: Boolean = false, small: Boolean = false): EditText =
        EditText(this).apply {
            this.hint = hint
            setHintTextColor(C_MUTED)
            setTextColor(C_TEXT)
            textSize = if (small) 14f else 15f
            isSingleLine = true
            background = rounded(C_FIELD_BG, C_LINE, 1, 10)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            if (number) {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            }
            onFocusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
                v.background = rounded(
                    if (hasFocus) C_CARD else C_FIELD_BG,
                    if (hasFocus) C_ACCENT else C_LINE,
                    if (hasFocus) 2 else 1,
                    10
                )
            }
        }

    private fun actionButton(
        labelText: String,
        style: ButtonStyle = ButtonStyle.PRIMARY,
        action: () -> Unit
    ): Button {
        val (normal, pressed, textColor, stroke) = when (style) {
            ButtonStyle.PRIMARY -> Quad(C_PRIMARY, C_PRIMARY_DARK, C_WHITE, null)
            ButtonStyle.SECONDARY -> Quad(C_MINT, C_MINT_PRESSED, C_PRIMARY, null)
            ButtonStyle.OUTLINE -> Quad(C_CARD, C_BG, C_PRIMARY, C_LINE)
            ButtonStyle.GHOST -> Quad(0x00000000, C_MINT, C_ACCENT, null)
        }
        return Button(this).apply {
            text = labelText
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            textSize = 15f
            setTextColor(textColor)
            background = pressable(normal, pressed, stroke, 12)
            stateListAnimator = null
            minHeight = dp(50)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener { action() }
        }
    }

    private data class Quad(val a: Int, val b: Int, val c: Int, val d: Int?)

    private fun infoBanner(message: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(C_MINT, null, 0, 12)
        setPadding(dp(14), dp(11), dp(14), dp(11))
        addView(text(message, 12.5f, false, C_PRIMARY))
    }

    private fun header(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(C_PRIMARY)
            setPadding(dp(12), dp(12), dp(16), dp(14))
        }
        if (onBack != null) {
            val back = TextView(this).apply {
                text = "←"
                textSize = 22f
                setTextColor(C_WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(4), dp(12), dp(4))
                setOnClickListener { onBack() }
            }
            bar.addView(back, lp(WRAP_CONTENT, WRAP_CONTENT, right = 6))
        } else {
            val badge = TextView(this).apply {
                text = "NME"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(C_WHITE)
                gravity = Gravity.CENTER
                background = rounded(C_ACCENT, null, 0, 10)
                setPadding(dp(8), dp(8), dp(8), dp(8))
            }
            bar.addView(badge, lp(WRAP_CONTENT, WRAP_CONTENT, right = 10))
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text(title, 20f, true, C_WHITE))
        if (!subtitle.isNullOrBlank()) {
            titles.addView(text(subtitle, 12.5f, false, C_SUBTLE_WHITE))
        }
        bar.addView(titles, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight = 1f))
        return bar
    }

    private fun screen(tag: String, title: String, subtitle: String? = null, onBack: (() -> Unit)? = null) {
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C_BG)
        }
        shell.addView(header(title, subtitle, onBack))
        currentScreen = tag
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }
        val sc = ScrollView(this).apply { setBackgroundColor(C_BG) }
        sc.addView(root, ViewGroup.LayoutParams(MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        shell.addView(sc, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(shell)
    }

    private fun summaryRow(name: String, valueView: TextView, accent: Boolean = false): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
            addView(
                text(name, if (accent) 15f else 14f, accent, if (accent) C_PRIMARY else C_MUTED),
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight = 1f)
            )
            addView(valueView, lp(WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

    // ---------- Screens ----------

    private fun showHome() {
        screen("home", "New Mitra Electric", "Habra • Billing & Invoice")
        val saved = JSONArray(prefs.getString("bills", "[]"))
        var total = 0.0
        for (i in 0 until saved.length()) {
            total += saved.getJSONObject(i).getJSONObject("data").optDouble("total", 0.0)
        }

        val info = card()
        info.addView(label("BUSINESS DETAILS"))
        info.addView(text("99/1 Jessore Road Habra (Opposite to Raja Market)", 14.5f))
        info.addView(text("North 24 Parganas, West Bengal – 743263", 14.5f))
        info.addView(text("Mobile: 9434568859", 14.5f, true, C_PRIMARY).apply {
            setPadding(0, dp(6), 0, 0)
        })
        root.addView(info, lp(bottom = 12))

        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val stat1 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(C_CARD, C_LINE, 1, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(2).toFloat()
        }
        stat1.addView(text("SAVED BILLS", 11.5f, true, C_MUTED))
        stat1.addView(text(saved.length().toString(), 22f, true, C_PRIMARY))
        stats.addView(stat1, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, right = 8, weight = 1f))

        val stat2 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(C_CARD, C_LINE, 1, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(2).toFloat()
        }
        stat2.addView(text("TOTAL BILLED", 11.5f, true, C_MUTED))
        stat2.addView(text(money(total), 17f, true, C_PRIMARY))
        stats.addView(stat2, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, left = 8, weight = 1f))
        root.addView(stats, lp(bottom = 14))

        root.addView(actionButton("＋  Create New Bill", ButtonStyle.PRIMARY) { showBill() }, lp(bottom = 10))
        root.addView(
            actionButton("▤  Saved Bills (${saved.length()})", ButtonStyle.SECONDARY) { showSaved() },
            lp(bottom = 14)
        )

        val note = card(14, C_MINT, null)
        note.addView(label("ABOUT THIS APP"))
        note.addView(
            text(
                "Supports GST and non-GST invoices with live totals. Thermal printing uses paired Bluetooth ESC/POS printers.",
                13f, false, C_PRIMARY
            )
        )
        root.addView(note)
    }

    private fun showBill(restore: Boolean = false) {
        billUiReady = false
        rows.clear()
        if (!restore) {
            lastInvoice = nextInvoice()
            currentDate = dateNow()
            formCustomer = ""
            formPhone = ""
            formDiscount = ""
            formGstRate = "18"
            formType = 0
            formItems = mutableListOf(Triple("", "1", ""))
        }
        screen("bill", "Create Bill", "New invoice", onBack = { showHome() })

        root.addView(infoBanner("Invoice $lastInvoice   •   $currentDate"), lp(bottom = 12))

        val customerCard = card()
        customerCard.addView(label("CUSTOMER DETAILS"))
        customer = field("Customer name")
        phone = field("Customer mobile number")
        customerCard.addView(customer, lp(bottom = 8))
        customerCard.addView(phone)
        root.addView(customerCard, lp(bottom = 12))

        val typeCard = card()
        typeCard.addView(label("BILL TYPE"))
        val segment = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(C_BG, C_LINE, 1, 10)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        nonGstChip = billChip("Non-GST Bill") { setBillType(0) }
        gstChip = billChip("GST Bill") { setBillType(1) }
        segment.addView(nonGstChip, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight = 1f))
        segment.addView(gstChip, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, left = 4, weight = 1f))
        typeCard.addView(segment)
        root.addView(typeCard, lp(bottom = 12))

        val itemsCard = card(14)
        itemsCard.addView(label("ITEMS"))
        itemsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        itemsCard.addView(itemsBox)
        itemsCard.addView(
            actionButton("＋  Add another item", ButtonStyle.OUTLINE) { addItem() },
            lp(top = 6)
        )
        root.addView(itemsCard, lp(bottom = 12))

        val chargesCard = card()
        chargesCard.addView(label("DISCOUNT & TAX"))
        discount = field("Discount amount (INR)", true)
        chargesCard.addView(discount)

        gstSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        gstSection.addView(label("GST RATE (%)").apply { setPadding(0, dp(12), 0, dp(8)) })
        gstRate = field("GST rate %", true).apply { setText("18") }
        gstSection.addView(gstRate)
        chargesCard.addView(gstSection, lp(top = 4))
        root.addView(chargesCard, lp(bottom = 12))

        val summaryCard = card(14, C_MINT, null)
        summaryCard.addView(label("LIVE SUMMARY"))
        subtotalValue = text(money(0.0), 14f, true, C_TEXT)
        summaryCard.addView(summaryRow("Subtotal", subtotalValue))
        discountValue = text(money(0.0), 14f, true, C_TEXT)
        summaryCard.addView(summaryRow("Discount", discountValue))
        gstValue = text(money(0.0), 14f, true, C_TEXT)
        gstRow = summaryRow("GST", gstValue)
        summaryCard.addView(gstRow)
        summaryCard.addView(divider(), lp(top = 6, bottom = 6))
        grandTotalValue = text(money(0.0), 20f, true, C_PRIMARY)
        summaryCard.addView(summaryRow("GRAND TOTAL", grandTotalValue, true))
        root.addView(summaryCard, lp(bottom = 14))

        root.addView(actionButton("Calculate & Preview", ButtonStyle.PRIMARY) { preview() }, lp(bottom = 10))
        root.addView(actionButton("Back to Home", ButtonStyle.GHOST) { showHome() })

        customer.setText(formCustomer)
        phone.setText(formPhone)
        discount.setText(formDiscount)
        gstRate.setText(formGstRate)
        watch(discount) { refreshTotals() }
        watch(gstRate) { refreshTotals() }
        setBillType(formType)
        formItems.forEach { (n, q, p) -> addItem(n, q, p) }
        billUiReady = true
        refreshTotals()
    }

    private fun billChip(title: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = title
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(11), dp(8), dp(11))
        setOnClickListener { onClick() }
    }

    private fun setBillType(index: Int) {
        billTypeIndex = index
        val selectedBg = C_PRIMARY
        val idleBg = C_CARD
        nonGstChip.apply {
            background = rounded(if (index == 0) selectedBg else idleBg, null, 0, 8)
            setTextColor(if (index == 0) C_WHITE else C_PRIMARY)
        }
        gstChip.apply {
            background = rounded(if (index == 1) selectedBg else idleBg, null, 0, 8)
            setTextColor(if (index == 1) C_WHITE else C_PRIMARY)
        }
        gstSection.visibility = if (index == 1) View.VISIBLE else View.GONE
        gstRow.visibility = if (index == 1) View.VISIBLE else View.GONE
        refreshTotals()
    }

    private fun addItem(name: String = "", qty: String = "1", price: String = "") {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(C_CARD, C_LINE, 1, 12)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val badge = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(C_PRIMARY)
            gravity = Gravity.CENTER
            background = rounded(C_MINT, null, 0, 8)
            setPadding(dp(6), dp(5), dp(6), dp(5))
        }
        top.addView(badge, lp(WRAP_CONTENT, WRAP_CONTENT, right = 8))

        val n = field("Product / item name", small = true)
        n.setText(name)
        top.addView(n, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight = 1f))

        val remove = TextView(this).apply {
            text = "×"
            textSize = 20f
            setTextColor(C_MUTED)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setOnClickListener {
                if (rows.size <= 1) {
                    toast("At least one item is required")
                    return@setOnClickListener
                }
                itemsBox.removeView(container)
                rows.removeAll { it.container === container }
                renumberItems()
                refreshTotals()
            }
        }
        top.addView(remove, lp(WRAP_CONTENT, WRAP_CONTENT, left = 4))
        container.addView(top)

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val q = field("Qty", true, true)
        q.setText(qty)
        val p = field("Rate INR", true, true)
        p.setText(price)
        val amount = text(money(0.0), 14f, true, C_PRIMARY, Gravity.END)
        bottom.addView(q, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, top = 8, weight = 0.8f))
        bottom.addView(p, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, top = 8, left = 6, weight = 1.2f))
        bottom.addView(amount, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, top = 8, left = 8, weight = 1f))
        container.addView(bottom)

        itemsBox.addView(container, lp(bottom = 8))
        val row = ItemRow(container, badge, n, q, p, amount, remove)
        rows.add(row)
        renumberItems()
        watch(q) { refreshTotals() }
        watch(p) { refreshTotals() }
        refreshTotals()
    }

    private fun renumberItems() {
        rows.forEachIndexed { i, r -> r.badge.text = (i + 1).toString() }
    }

    private fun watch(view: EditText, changed: () -> Unit) {
        view.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = changed()
        })
    }

    private fun number(e: EditText) = e.text.toString().toDoubleOrNull() ?: 0.0
    private fun money(v: Double) = "INR" + String.format(Locale("en", "IN"), "%.2f", v)
    private fun qtyText(v: Double) =
        if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale("en", "IN"), "%.2f", v)

    private fun calculate(): JSONObject {
        val arr = JSONArray()
        var subtotal = 0.0
        rows.forEach { r ->
            val q = number(r.qty)
            val p = number(r.price)
            val total = q * p
            if (r.name.text.isNotBlank() && q > 0) {
                arr.put(
                    JSONObject()
                        .put("name", r.name.text.toString())
                        .put("qty", q)
                        .put("price", p)
                        .put("total", total)
                )
                subtotal += total
            }
        }
        val disc = number(discount).coerceAtMost(subtotal).coerceAtLeast(0.0)
        val taxable = subtotal - disc
        val gst = if (billTypeIndex == 1) taxable * (number(gstRate) / 100.0) else 0.0
        return JSONObject()
            .put("items", arr)
            .put("subtotal", subtotal)
            .put("discount", disc)
            .put("taxable", taxable)
            .put("gst", gst)
            .put("total", taxable + gst)
    }

    private fun refreshTotals() {
        if (!billUiReady) return
        val data = calculate()
        rows.forEach { r -> r.amount.text = money(number(r.qty) * number(r.price)) }
        subtotalValue.text = money(data.getDouble("subtotal"))
        discountValue.text = "-" + money(data.getDouble("discount"))
        gstValue.text = money(data.getDouble("gst"))
        grandTotalValue.text = money(data.getDouble("total"))
    }

    private fun captureForm() {
        formCustomer = customer.text.toString()
        formPhone = phone.text.toString()
        formDiscount = discount.text.toString()
        formGstRate = gstRate.text.toString()
        formType = billTypeIndex
        formItems = rows.map {
            Triple(it.name.text.toString(), it.qty.text.toString(), it.price.text.toString())
        }.toMutableList()
    }

    private fun preview() {
        val data = calculate()
        if (data.getJSONArray("items").length() == 0) {
            toast("Add at least one valid item")
            return
        }
        captureForm()
        val invoice = JSONObject()
            .put("number", lastInvoice)
            .put("date", currentDate)
            .put("customer", customer.text.toString())
            .put("phone", phone.text.toString())
            .put("type", if (billTypeIndex == 1) "GST Bill" else "Non-GST Bill")
            .put("data", data)
        showInvoiceScreen("Bill Preview", "New invoice", "preview", invoice, fromSaved = false)
    }

    private fun showInvoiceScreen(
        title: String, subtitle: String, tag: String,
        invoice: JSONObject, fromSaved: Boolean
    ) {
        screen(tag, title, subtitle, onBack = { if (fromSaved) showSaved() else showBill(restore = true) })
        root.addView(invoiceCard(invoice), lp(bottom = 14))
        val receipt = invoiceText(invoice)
        if (!fromSaved) {
            root.addView(infoBanner("Review the invoice before printing. Prints use a compact thermal receipt layout."), lp(bottom = 14))
            root.addView(
                actionButton("Print on Bluetooth Thermal Printer", ButtonStyle.PRIMARY) { choosePrinter(receipt) },
                lp(bottom = 10)
            )
            root.addView(
                actionButton("Save Bill", ButtonStyle.SECONDARY) {
                    saveBill(invoice)
                    toast("Bill saved")
                    showHome()
                },
                lp(bottom = 10)
            )
            root.addView(actionButton("Back to Edit", ButtonStyle.OUTLINE) { showBill(restore = true) })
        } else {
            root.addView(actionButton("Print", ButtonStyle.PRIMARY) { choosePrinter(receipt) }, lp(bottom = 10))
            root.addView(actionButton("Back to Saved Bills", ButtonStyle.OUTLINE) { showSaved() })
        }
    }

    private fun invoiceCard(inv: JSONObject): LinearLayout {
        val d = inv.getJSONObject("data")
        val items = d.getJSONArray("items")
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(C_CARD, C_LINE, 1, 14)
            elevation = dp(2).toFloat()
        }
        card.addView(View(this).apply { setBackgroundColor(C_PRIMARY) }, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)))
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        card.addView(body, lp())

        body.addView(text("NEW MITRA ELECTRIC", 18f, true, C_PRIMARY, Gravity.CENTER))
        body.addView(text("HABRA", 12f, true, C_MUTED, Gravity.CENTER))
        body.addView(text("Habra Jessore Road, Opp. BOI, North 24 Pgs, WB - 743263", 12f, false, C_MUTED, Gravity.CENTER))
        body.addView(text("Mob: 9434568859", 12f, false, C_MUTED, Gravity.CENTER).apply {
            setPadding(0, 0, 0, dp(10))
        })
        body.addView(divider(), lp(top = 4, bottom = 10))

        body.addView(text("Invoice: ${inv.getString("number")}", 14f, true, C_TEXT))
        body.addView(text("Date: ${inv.getString("date")}", 13f, false, C_MUTED))
        body.addView(text("Customer: ${inv.optString("customer", "Walk-in").ifBlank { "Walk-in" }}", 14f, false, C_TEXT))
        if (inv.optString("phone").isNotBlank()) {
            body.addView(text("Mobile: ${inv.optString("phone")}", 13f, false, C_MUTED))
        }
        val type = inv.getString("type")
        body.addView(
            TextView(this).apply {
                text = type
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (type == "GST Bill") C_AMBER else C_PRIMARY)
                background = rounded(if (type == "GST Bill") C_AMBER_BG else C_MINT, null, 0, 8)
                setPadding(dp(10), dp(5), dp(10), dp(5))
            },
            lp(WRAP_CONTENT, WRAP_CONTENT, top = 8, bottom = 8)
        )
        body.addView(divider(), lp(bottom = 4))

        for (i in 0 until items.length()) {
            val x = items.getJSONObject(i)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }
            val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            left.addView(text(x.getString("name"), 14f, true, C_TEXT))
            left.addView(
                text("${qtyText(x.getDouble("qty"))} × ${money(x.getDouble("price"))}", 12f, false, C_MUTED)
            )
            row.addView(left, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight = 1f))
            row.addView(text(money(x.getDouble("total")), 14f, true, C_PRIMARY, Gravity.END))
            body.addView(row)
            body.addView(divider())
        }

        body.addView(invoiceTotalRow("Subtotal", money(d.getDouble("subtotal")), false), lp(top = 10))
        body.addView(invoiceTotalRow("Discount", "-" + money(d.getDouble("discount")), false))
        if (d.getDouble("gst") > 0) {
            body.addView(invoiceTotalRow("GST", money(d.getDouble("gst")), false))
        }
        body.addView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(C_MINT, null, 0, 10)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                addView(invoiceTotalRow("GRAND TOTAL", money(d.getDouble("total")), true))
            },
            lp(top = 8, bottom = 10)
        )
        body.addView(text("Thank you! Visit again.", 13f, false, C_MUTED, Gravity.CENTER))
        return card
    }

    private fun invoiceTotalRow(name: String, value: String, accent: Boolean): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, dp(3))
            addView(
                text(name, if (accent) 14f else 13.5f, accent, if (accent) C_PRIMARY else C_MUTED),
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight = 1f)
            )
            addView(
                text(value, if (accent) 18f else 13.5f, true, if (accent) C_PRIMARY else C_TEXT, Gravity.END),
                lp(WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }

    private fun invoiceText(inv: JSONObject): String {
        val d = inv.getJSONObject("data")
        val a = d.getJSONArray("items")
        val b = StringBuilder()
        b.append("       NEW MITRA ELECTRIC\n")
        b.append("              HABRA\n")
        b.append("Habra Jessore Road, Opp. BOI\nNorth 24 Pgs, WB - 743263\nMob: 9434568859\n")
        b.append("--------------------------------\n")
        b.append("Invoice: ${inv.getString("number")}\nDate: ${inv.getString("date")}\n")
        b.append("Customer: ${inv.optString("customer", "Walk-in")}\n")
        if (inv.optString("phone").isNotBlank()) b.append("Mobile: ${inv.optString("phone")}\n")
        b.append("Type: ${inv.getString("type")}\n--------------------------------\n")
        b.append(String.format("%-15s %3s %7s\n", "Item", "Qty", "Amount"))
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            b.append(String.format("%-15s %3s %7.2f\n", x.getString("name").take(15), x.getDouble("qty"), x.getDouble("total")))
        }
        b.append("--------------------------------\n")
        b.append("Subtotal: ${money(d.getDouble("subtotal"))}\n")
        b.append("Discount: ${money(d.getDouble("discount"))}\n")
        if (d.getDouble("gst") > 0) b.append("GST: ${money(d.getDouble("gst"))}\n")
        b.append("GRAND TOTAL: ${money(d.getDouble("total"))}\n")
        b.append("--------------------------------\n       Thank you! Visit again.\n\n\n")
        return b.toString()
    }

    private fun saveBill(inv: JSONObject) {
        val list = JSONArray(prefs.getString("bills", "[]"))
        list.put(inv)
        prefs.edit().putString("bills", list.toString()).apply()
    }

    private fun showSaved() {
        screen("saved", "Saved Bills", "Local invoice history", onBack = { showHome() })
        val search = field("Search by invoice number or customer")
        root.addView(search, lp(bottom = 12))
        savedListBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(savedListBox)
        renderSavedBills("")
        watch(search) { renderSavedBills(search.text.toString().trim()) }
        root.addView(actionButton("Back to Home", ButtonStyle.OUTLINE) { showHome() }, lp(top = 14))
    }

    private fun renderSavedBills(query: String) {
        savedListBox.removeAllViews()
        val list = JSONArray(prefs.getString("bills", "[]"))
        val matches = mutableListOf<JSONObject>()
        for (i in list.length() - 1 downTo 0) {
            val inv = list.getJSONObject(i)
            if (query.isEmpty() ||
                inv.optString("number").contains(query, true) ||
                inv.optString("customer").contains(query, true)
            ) {
                matches.add(inv)
            }
        }
        if (matches.isEmpty()) {
            val empty = card(20, C_CARD, C_LINE)
            empty.addView(
                text(
                    if (query.isEmpty()) "No saved bills yet" else "No bills match \"$query\"",
                    14f, false, C_MUTED, Gravity.CENTER
                )
            )
            savedListBox.addView(empty)
            return
        }
        matches.forEach { inv -> savedListBox.addView(savedBillCard(inv), lp(bottom = 10)) }
    }

    private fun savedBillCard(inv: JSONObject): LinearLayout {
        val data = inv.getJSONObject("data")
        val isGst = inv.optString("type") == "GST Bill"
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pressable(C_CARD, C_BG, C_LINE, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(2).toFloat()
            isClickable = true
            setOnClickListener { showInvoiceScreen("Saved Invoice", inv.optString("number"), "saved_invoice", inv, true) }

            val top = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(text(inv.optString("number"), 14f, true, C_TEXT), lp(0, WRAP_CONTENT, weight = 1f))
            top.addView(text(money(data.getDouble("total")), 15f, true, C_PRIMARY))
            addView(top)

            val mid = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            mid.addView(
                text(inv.optString("customer", "Walk-in").ifBlank { "Walk-in" }, 13.5f, false, C_TEXT),
                lp(0, WRAP_CONTENT, top = 4, weight = 1f)
            )
            if (isGst) {
                mid.addView(
                    TextView(this@MainActivity).apply {
                        text = "GST"
                        textSize = 11f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(C_AMBER)
                        background = rounded(C_AMBER_BG, null, 0, 6)
                        setPadding(dp(7), dp(3), dp(7), dp(3))
                    },
                    lp(WRAP_CONTENT, WRAP_CONTENT, top = 4, right = 8)
                )
            }
            mid.addView(text("›", 20f, false, C_MUTED, Gravity.END))
            addView(mid)

            addView(text(inv.optString("date"), 12f, false, C_MUTED), lp(top = 2))
        }
    }

    private fun nextInvoice(): String {
        val n = prefs.getInt("seq", 0) + 1
        prefs.edit().putInt("seq", n).apply()
        lastInvoice = "NME-${SimpleDateFormat("yyMMdd", Locale.US).format(Date())}-${n.toString().padStart(4, '0')}"
        return lastInvoice
    }

    private fun dateNow() = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date())
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun choosePrinter(content: String) {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            toast("This phone has no Bluetooth")
            return
        }
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 42)
            toast("Grant Bluetooth permission, then tap Print again")
            return
        }
        val devices = try {
            adapter.bondedDevices.toList()
        } catch (e: Exception) {
            emptyList()
        }
        if (devices.isEmpty()) {
            toast("Pair your thermal printer in Android Bluetooth settings first")
            return
        }
        val names = devices.map { "${it.name} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose paired printer")
            .setItems(names) { _, which -> Thread { sendToPrinter(devices[which], content) }.start() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun sendToPrinter(device: BluetoothDevice, content: String) {
        var socket: BluetoothSocket? = null
        try {
            val uuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
            socket = device.createRfcommSocketToServiceRecord(uuid)
            socket.connect()
            val out: OutputStream = socket.outputStream
            out.write(byteArrayOf(0x1B, 0x40))
            out.write(content.toByteArray(Charsets.UTF_8))
            out.write(byteArrayOf(0x1D, 0x56, 0x41, 0x10))
            out.flush()
            runOnUiThread { toast("Print data sent to ${device.name}") }
        } catch (e: Exception) {
            runOnUiThread { toast("Printer error: ${e.message}") }
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }
}
