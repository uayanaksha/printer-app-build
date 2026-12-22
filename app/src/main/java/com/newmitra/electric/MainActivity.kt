package com.newmitra.electric

import android.Manifest
import android.app.*
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.*
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.UUID

class MainActivity : Activity() {
    private val green = 0xFF123B32.toInt()
    private val prefs by lazy { getSharedPreferences("billing", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private lateinit var customer: EditText
    private lateinit var phone: EditText
    private lateinit var billType: Spinner
    private lateinit var discount: EditText
    private lateinit var gstRate: EditText
    private lateinit var itemsBox: LinearLayout
    private val rows = mutableListOf<ItemRow>()
    private var lastInvoice = ""

    data class ItemRow(val name: EditText, val qty: EditText, val price: EditText)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun text(s: String, size: Float = 15f, bold: Boolean = false): TextView =
        TextView(this).apply { text=s; textSize=size; setTextColor(0xFF202A26.toInt()); if (bold) setTypeface(null, Typeface.BOLD); setPadding(dp(4),dp(7),dp(4),dp(7)) }
    private fun field(hint: String, number: Boolean = false): EditText =
        EditText(this).apply { this.hint=hint; textSize=15f; isSingleLine=true; setPadding(dp(10),0,dp(10),0); if(number) inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL }
    private fun button(label: String, action: () -> Unit) = Button(this).apply { text=label; setTextColor(-1); setBackgroundColor(green); setOnClickListener { action() } }
    private fun screen(title: String) {
        root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(0xFFF4F7F5.toInt()); setPadding(dp(16),dp(12),dp(16),dp(18)) }
        val sc = ScrollView(this); sc.addView(root); setContentView(sc)
        root.addView(TextView(this).apply { text=title; textSize=23f; typeface=Typeface.DEFAULT_BOLD; setTextColor(green); setPadding(0,dp(8),0,dp(14)) })
    }
    private fun showHome() {
        screen("NEW MITRA ELECTRIC")
        root.addView(text("HABRA  •  BILLING & INVOICE",13f,true))
        root.addView(text("Habra Jessore Road, Opposite of BOI\nNorth 24 Parganas, WB – 743263\nMobile: 9434568859",14f))
        root.addView(button("＋  CREATE NEW BILL") { showBill() })
        root.addView(button("▤  SAVED BILLS") { showSaved() })
        root.addView(text("Supports GST and non-GST invoices. Thermal printing uses paired Bluetooth ESC/POS printers.",13f))
    }
    private fun showBill() {
        rows.clear(); screen("Create Bill")
        root.addView(text("Invoice: ${nextInvoice()}   •   ${dateNow()}",13f,true))
        customer=field("Customer name")
        phone=field("Customer mobile")
        root.addView(customer); root.addView(phone)
        billType=Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("Non-GST Bill","GST Bill")) }
        root.addView(text("Bill type",13f,true)); root.addView(billType)
        root.addView(text("Items",18f,true))
        itemsBox=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }; root.addView(itemsBox)
        addItem()
        root.addView(button("+ Add item") { addItem() })
        discount=field("Discount amount (INR)",true); gstRate=field("GST rate % (default 18)",true).apply { setText("18") }
        root.addView(discount)
        root.addView(gstRate)
        root.addView(button("CALCULATE & PREVIEW") { preview() })
        root.addView(button("BACK") { showHome() })
    }
    private fun addItem() {
        val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        val n=field("Product",false); val q=field("Qty",true).apply { setText("1") }; val p=field("Rate INR",true)
        line.addView(n,LinearLayout.LayoutParams(0,dp(54),2f))
        line.addView(q,LinearLayout.LayoutParams(0,dp(54),0.8f))
        line.addView(p,LinearLayout.LayoutParams(0,dp(54),1.2f))
        itemsBox.addView(line); rows.add(ItemRow(n,q,p))
    }
    private fun number(e: EditText) = e.text.toString().toDoubleOrNull() ?: 0.0
    private fun money(v: Double) = "INR" + String.format(Locale("en","IN"),"%.2f",v)
    private fun calculate(): JSONObject {
        val arr=JSONArray(); var subtotal=0.0
        rows.forEach { r ->
            val q=number(r.qty); val p=number(r.price); val total=q*p
            if(r.name.text.isNotBlank() && q>0) {
                arr.put(JSONObject().put("name",r.name.text.toString()).put("qty",q).put("price",p).put("total",total)); subtotal+=total
            }
        }
        val disc=number(discount).coerceAtMost(subtotal).coerceAtLeast(0.0)
        val taxable=subtotal-disc
        val gst=if(billType.selectedItemPosition==1) taxable*(number(gstRate)/100.0) else 0.0
        return JSONObject().put("items",arr).put("subtotal",subtotal).put("discount",disc).put("taxable",taxable).put("gst",gst).put("total",taxable+gst)
    }
    private fun preview() {
        val data=calculate()
        if(data.getJSONArray("items").length()==0) { toast("Add at least one valid item"); return }
        val invoice=JSONObject().put("number",lastInvoice).put("date",dateNow()).put("customer",customer.text.toString()).put("phone",phone.text.toString()).put("type",billType.selectedItem.toString()).put("data",data)
        val content=invoiceText(invoice)
        screen("Bill Preview")
        root.addView(TextView(this).apply { text=content; typeface=Typeface.MONOSPACE; textSize=13f; setTextColor(0xFF111111.toInt()); setPadding(dp(8),dp(8),dp(8),dp(8)) })
        root.addView(button("PRINT ON BLUETOOTH THERMAL PRINTER") { choosePrinter(content) })
        root.addView(button("SAVE BILL") { saveBill(invoice); toast("Bill saved"); showHome() })
        root.addView(button("BACK TO EDIT") { showBill() })
    }
    private fun invoiceText(inv: JSONObject): String {
        val d=inv.getJSONObject("data"); val a=d.getJSONArray("items")
        val b=StringBuilder()
        b.append("       NEW MITRA ELECTRIC\n")
        b.append("              HABRA\n")
        b.append("Habra Jessore Road, Opp. BOI\nNorth 24 Pgs, WB - 743263\nMob: 9434568859\n")
        b.append("--------------------------------\n")
        b.append("Invoice: ${inv.getString("number")}\nDate: ${inv.getString("date")}\n")
        b.append("Customer: ${inv.optString("customer","Walk-in")}\n")
        if(inv.optString("phone").isNotBlank()) b.append("Mobile: ${inv.optString("phone")}\n")
        b.append("Type: ${inv.getString("type")}\n--------------------------------\n")
        b.append(String.format("%-15s %3s %7s\n","Item","Qty","Amount"))
        for(i in 0 until a.length()) { val x=a.getJSONObject(i); b.append(String.format("%-15s %3s %7.2f\n",x.getString("name").take(15),x.getDouble("qty"),x.getDouble("total"))) }
        b.append("--------------------------------\n")
        b.append("Subtotal: ${money(d.getDouble("subtotal"))}\n")
        b.append("Discount: ${money(d.getDouble("discount"))}\n")
        if(d.getDouble("gst")>0) b.append("GST: ${money(d.getDouble("gst"))}\n")
        b.append("GRAND TOTAL: ${money(d.getDouble("total"))}\n")
        b.append("--------------------------------\n       Thank you! Visit again.\n\n\n")
        return b.toString()
    }
    private fun saveBill(inv: JSONObject) {
        val list=JSONArray(prefs.getString("bills","[]"))
        list.put(inv); prefs.edit().putString("bills",list.toString()).apply()
    }
    private fun showSaved() {
        screen("Saved Bills")
        val list=JSONArray(prefs.getString("bills","[]"))
        if(list.length()==0) root.addView(text("No saved bills yet"))
        for(i in list.length()-1 downTo 0) {
            val inv=list.getJSONObject(i)
            root.addView(button("${inv.optString("number")}  •  ${inv.optString("customer","Walk-in")}  •  ${money(inv.getJSONObject("data").getDouble("total"))}") {
                val c=invoiceText(inv); screen("Saved Invoice"); root.addView(text(c,13f)); root.addView(button("PRINT") { choosePrinter(c) })
            })
        }
        root.addView(button("BACK") { showHome() })
    }
    private fun nextInvoice(): String {
        val n=prefs.getInt("seq",0)+1; prefs.edit().putInt("seq",n).apply()
        lastInvoice="NME-${SimpleDateFormat("yyMMdd",Locale.US).format(Date())}-${n.toString().padStart(4,'0')}"
        return lastInvoice
    }
    private fun dateNow()=SimpleDateFormat("dd-MM-yyyy HH:mm",Locale.getDefault()).format(Date())
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()

    private fun choosePrinter(content:String) {
        val adapter=BluetoothAdapter.getDefaultAdapter()
        if(adapter==null) { toast("This phone has no Bluetooth"); return }
        if(Build.VERSION.SDK_INT>=31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT),42); toast("Grant Bluetooth permission, then tap Print again"); return
        }
        val devices=try { adapter.bondedDevices.toList() } catch(e:Exception) { emptyList() }
        if(devices.isEmpty()) { toast("Pair your thermal printer in Android Bluetooth settings first"); return }
        val names=devices.map { "${it.name} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choose paired printer").setItems(names) { _,which -> Thread { sendToPrinter(devices[which],content) }.start() }.setNegativeButton("Cancel",null).show()
    }
    private fun sendToPrinter(device:BluetoothDevice, content:String) {
        var socket:BluetoothSocket?=null
        try {
            val uuid=UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
            socket=device.createRfcommSocketToServiceRecord(uuid); socket.connect()
            val out:OutputStream=socket.outputStream
            out.write(byteArrayOf(0x1B,0x40))
            out.write(content.toByteArray(Charsets.UTF_8))
            out.write(byteArrayOf(0x1D,0x56,0x41,0x10)); out.flush()
            runOnUiThread { toast("Print data sent to ${device.name}") }
        } catch(e:Exception) { runOnUiThread { toast("Printer error: ${e.message}") } }
        finally { try { socket?.close() } catch(_:Exception){} }
    }
}
