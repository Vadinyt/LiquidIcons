package io.github.vadinyt.liquidicons

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONObject
import java.io.File
import java.text.NumberFormat
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var art: Artwork
    private lateinit var content: LinearLayout
    private lateinit var nav: LinearLayout
    private var catalog: Catalog? = null
    private var page = "Home"
    private var query = ""
    private var category = "All"
    private var missingOnly = false
    private var generation = 0
    private var totals = JSONObject()
    private var pending: File? = null
    private var backBinding: Any? = null
    private val repo = "https://github.com/Vadinyt/LiquidIcons"
    private val format = NumberFormat.getIntegerInstance()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        page = state?.getString("page") ?: "Home"
        query = state?.getString("query").orEmpty()
        category = state?.getString("category") ?: "All"
        missingOnly = state?.getBoolean("missing") ?: false
        pending = state?.getString("export")?.let(::File)
        art = Artwork(applicationContext)
        val root = column().apply { setBackgroundColor(BG) }
        root.setOnApplyWindowInsetsListener { view, ins ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
            }
            ins
        }
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        content = column().apply { setPadding(dp(18),dp(10),dp(18),0) }
        root.addView(content,LinearLayout.LayoutParams(-1,0,1f))
        nav=LinearLayout(this).also { root.addView(it,-1,dp(54)) }
        setContentView(root)
        drawPage()
        worker.execute {
            runCatching {
                val counts = assets.open("counts.json").bufferedReader().use { JSONObject(it.readText()) }
                counts to Catalog.read(this)
            }.onSuccess { (counts, result) ->
                ui { totals=counts; catalog=result; drawPage() }
            }.onFailure { ui { message("The installed catalog could not be opened.") } }
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("page",page); out.putString("query",query); out.putString("category",category)
        out.putBoolean("missing",missingOnly); out.putString("export",pending?.absolutePath)
    }
    override fun onDestroy() { art.close(); worker.shutdown(); super.onDestroy() }
    private fun ui(block: () -> Unit) = runOnUiThread { if (!isFinishing && !isDestroyed) block() }
    private fun message(text: String) = Toast.makeText(this,text,Toast.LENGTH_LONG).show()
    private fun go(target: String) {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(content.windowToken,0)
        page=target; drawPage()
    }
    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (Build.VERSION.SDK_INT < 33 && keyCode == android.view.KeyEvent.KEYCODE_BACK && page != "Home") {
            go("Home")
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    @android.annotation.TargetApi(33)
    private fun updateBackNavigation() {
        (backBinding as? android.window.OnBackInvokedCallback)?.let(onBackInvokedDispatcher::unregisterOnBackInvokedCallback)
        backBinding = null
        if (page != "Home") {
            val callback = android.window.OnBackInvokedCallback { go("Home") }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            backBinding = callback
        }
    }

    private fun drawPage() {
        generation++
        if (Build.VERSION.SDK_INT >= 33) updateBackNavigation()
        content.removeAllViews(); nav.removeAllViews()
        for (tab in listOf("Home","Icons","Apps","Guide")) {
            val current = tab==page
            val button=action(tab) { if (!current) go(tab) }.apply {
                setTextColor(if(current) ACCENT else MUTED); textSize=14f
                background=surface(if(current) CARD else BG,12)
                isSelected=current
            }
            nav.addView(button,LinearLayout.LayoutParams(0,-1,1f))
        }
        val library=catalog
        if(library==null) {
            content.addView(label("LiquidIcons",32,TEXT,true))
            content.addView(ProgressBar(this),dp(40),dp(40))
            return
        }
        when(page) {
            "Icons"->icons(library)
            "Apps"->installed(library)
            "Guide"->guide()
            "About"->about()
            else->home(library)
        }
    }

    private fun heading(parent: LinearLayout, title: String, subtitle: String?=null) {
        parent.addView(label(title,32,TEXT,true))
        if(subtitle!=null) parent.addView(label(subtitle,15,MUTED).apply { setPadding(0,dp(4),0,dp(12)) })
    }
    private fun scrolling(): LinearLayout {
        val inner=column()
        content.addView(ScrollView(this).apply { isFillViewport=true; addView(inner) },-1,-1)
        return inner
    }
    private fun section(parent: LinearLayout, title:String, body:String) {
        parent.addView(label(title,18,TEXT,true).apply { setPadding(0,dp(18),0,dp(4)) })
        parent.addView(label(body,15,MUTED).apply { setLineSpacing(dp(2).toFloat(),1f); setTextIsSelectable(true) })
    }

    private fun home(library: Catalog) {
        val box=scrolling()
        heading(box,"LiquidIcons","Liquid Clear")
        val hero=LinearLayout(this).apply {
            gravity=Gravity.CENTER
            background=GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xff565390.toInt(),0xff273b73.toInt(),0xff14253c.toInt())).apply { cornerRadius=dp(22).toFloat() }
        }
        box.addView(hero,-1,dp(116))
        listOf("li_generic_dialer","li_google_chrome","li_instagram","li_github").forEach { key ->
            val item=library.icons.firstOrNull { it.resource==key } ?: return@forEach
            val view=ImageView(this).apply { contentDescription=item.label; setOnClickListener { showIcon(item) } }
            hero.addView(view,LinearLayout.LayoutParams(0,dp(62),1f))
            art.bind(view,key) { art.load(item) }
        }
        section(box,"Icon library", "${format.format(totals.getInt("unique_icons"))} distinct icons · ${format.format(totals.getInt("packages"))} mapped packages")
        box.addView(action("Browse icons") { go("Icons") })
        section(box,"On this device","Check the launcher activities exposed by your installed apps.")
        box.addView(action("Check coverage") { go("Apps") })
        box.addView(action("Theme Park guide") { go("Guide") })
        box.addView(action("About & licenses") { go("About") })
    }

    private fun icons(library: Catalog) {
        heading(content,"Icons")
        val search=EditText(this).apply {
            hint="Search icons"; isSingleLine=true; setText(query); setSelection(text.length)
            inputType=android.text.InputType.TYPE_CLASS_TEXT
        }
        content.isFocusableInTouchMode=true
        content.addView(search,-1,dp(50))
        val groups=listOf("All")+library.icons.map { it.group }.distinct().sorted()
        val filters=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        val picker=Spinner(this)
        picker.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,groups)
        picker.setSelection(groups.indexOf(category).coerceAtLeast(0))
        filters.addView(picker,LinearLayout.LayoutParams(0,dp(48),1f))
        val count=label("",13,MUTED)
        filters.addView(count)
        content.addView(filters)
        val adapter=IconGrid(this,art)
        val grid=GridView(this).apply {
            columnWidth=dp(78); numColumns=GridView.AUTO_FIT; stretchMode=GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing=dp(5); this.adapter=adapter; clipToPadding=false
            setOnItemClickListener { _,_,index,_-> showIcon(adapter.getItem(index)) }
        }
        content.addView(grid,-1,-1)
        fun filter() {
            adapter.rows=filterIcons(library.icons,query,category)
            count.text=if(adapter.count==0) "No matching icons" else format.format(adapter.count)
            grid.setSelection(0)
        }
        search.addTextChangedListener(object:TextWatcher {
            override fun afterTextChanged(s: Editable?) { query=s.toString(); filter() }
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {}
        })
        picker.onItemSelectedListener=object:AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long) {
                if(category!=groups[position]) { category=groups[position]; filter() }
            }
            override fun onNothingSelected(parent:AdapterView<*>?) {}
        }
        filter()
    }

    private fun installed(library: Catalog) {
        heading(content,"Installed apps")
        val info=label("Checking launchable activities…",14,MUTED)
        content.addView(info)
        val toggle=CheckBox(this).apply { text="Missing icons only"; isChecked=missingOnly }
        content.addView(toggle)
        val exportCoverage=action("Export component list") {}.apply { isEnabled=false }
        content.addView(exportCoverage)
        val list=ListView(this)
        content.addView(list,-1,-1)
        val current=generation
        worker.execute {
            runCatching { library.scan(this) }.onSuccess { apps -> ui {
                if (generation!=current) return@ui
                val covered=apps.count { it.icon!=null }
                exportCoverage.isEnabled=true
                exportCoverage.setOnClickListener {
                    AlertDialog.Builder(this).setTitle("Export component list?")
                        .setMessage("This local JSON contains app names, packages, launcher activities and matched icon names for your current profile. Review it before sharing. No account data or icons are included.")
                        .setPositiveButton("Export") { _,_-> save("LiquidIcons-components.json","application/json") { Exports.coverage(this,apps) } }
                        .setNegativeButton("Cancel",null).show()
                }
                fun refresh() {
                    val rows=if(missingOnly) apps.filter { it.icon==null } else apps
                    list.adapter=InstalledList(this,art,rows)
                    info.text="$covered of ${apps.size} launchable activities covered · ${apps.size-covered} missing"
                    list.setOnItemClickListener { _,_,index,_-> val app=rows[index]; app.icon?.let(::showIcon) ?: showMissing(app) }
                }
                toggle.setOnCheckedChangeListener { _,checked-> missingOnly=checked; refresh() }
                refresh()
            } }.onFailure { ui { info.text="Could not read the installed app list." } }
        }
    }

    private fun preview(image: Bitmap): ImageView = ImageView(this).apply {
        setPadding(dp(32),dp(20),dp(32),dp(20)); setImageBitmap(image)
        scaleType=ImageView.ScaleType.FIT_CENTER
        background=surface(0xff343e59.toInt())
        minimumHeight=dp(150); adjustViewBounds=true
    }
    private fun showIcon(icon: Icon) {
        worker.execute {
            runCatching { art.load(icon) }.onSuccess { bitmap -> ui {
                AlertDialog.Builder(this).setTitle(icon.label).setView(preview(bitmap))
                    .setPositiveButton("Export PNG") { _,_-> save(icon.resource+".png","image/png") { Exports.packaged(this,icon) } }
                    .setNegativeButton("Close",null).show()
            } }.onFailure { ui { message("Could not open this icon.") } }
        }
    }
    private fun showMissing(app: Installed) {
        worker.execute {
            runCatching {
                art.raster(app.info.loadIcon(packageManager)) to art.monochrome(app)
            }.onSuccess { (original,generated) -> ui {
                val box=column().apply { setPadding(dp(20),dp(8),dp(20),0) }
                box.addView(label(app.component.flattenToString(),13,MUTED).apply { setTextIsSelectable(true) })
                box.addView(preview(generated ?: original),-1,dp(140))
                box.addView(label(if(generated!=null) "Liquid Clear preview from the app’s monochrome layer. Apply the exported PNG manually."
                    else "Installed icon. This app supplies no usable monochrome layer.",14,MUTED))
                val dialog=AlertDialog.Builder(this).setTitle(app.label).setView(box)
                    .setPositiveButton("Save request") { _,_-> save("icon-request-"+app.component.packageName+".zip","application/zip") { Exports.request(this,app,art) } }
                    .setNegativeButton("Close",null)
                if(generated!=null) dialog.setNeutralButton("Export PNG") { _,_-> save(app.component.packageName+".png","image/png") { Exports.png(this,generated) } }
                dialog.show()
            } }.onFailure { ui { message("The app icon is no longer available.") } }
        }
    }
    @Suppress("DEPRECATION")
    private fun save(name: String,mime: String,create: ()->File) {
        worker.execute {
            runCatching(create).onSuccess { file -> ui {
                pending=file
                val intent=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(mime).putExtra(Intent.EXTRA_TITLE,name)
                try { startActivityForResult(intent,701) }
                catch (_:ActivityNotFoundException) { pending=null; file.delete(); message("No document picker is available.") }
            } }.onFailure { ui { message("Could not prepare the export.") } }
        }
    }
    @Deprecated("Platform document-picker callback")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode!=701) return
        val file=pending ?: return
        pending=null
        val uri=data?.data
        if(resultCode!=RESULT_OK || uri==null) { file.delete(); return }
        worker.execute {
            val result=runCatching {
                val output=contentResolver.openOutputStream(uri,"wt") ?: error("No output stream")
                output.use { sink->file.inputStream().use { it.copyTo(sink) } }
            }
            file.delete()
            ui { message(if(result.isSuccess) "Export saved." else "The document provider could not save the export.") }
        }
    }

    private fun guide() {
        val box=scrolling()
        heading(box,"Apply","Samsung One UI Home")
        section(box,"1. Open Theme Park","In Good Lock, install and open Theme Park. Choose Icon, then Create new.")
        section(box,"2. Choose LiquidIcons","Tap Iconpack and select LiquidIcons. Leave the color, frame and shape controls at their defaults to preserve the transparent surface.")
        section(box,"3. Save and apply","Save the icon theme, give it a name, select the saved theme and tap Apply. To restore the original look, select the default icon theme.")
        section(box,"Individual icons","Export a PNG from the library or an available monochrome preview. In Theme Park’s icon editor, open Change icons, select the app, and choose the PNG from Gallery. Save and apply the edited theme. Menu labels vary by version.")
        section(box,"Other launchers","Open your launcher’s appearance or home settings, find Icon pack or Icon theme, and select LiquidIcons. A launcher may also offer a per-app icon picker.")
        section(box,"Request an icon","Open Apps and select a missing activity. Save request creates a local ZIP with its label, package, activity and current icon. Review the archive before sharing. Submit the text fields in a GitHub icon request.")
        box.addView(action("Open icon requests") { browse(repo+"/issues/new?template=icon-request.yml") })
    }

    private fun about() {
        val box=scrolling()
        heading(box,"About","LiquidIcons · "+packageManager.getPackageInfo(packageName,0).versionName)
        section(box,"Liquid Clear","The launcher draws static transparent PNGs. Your wallpaper shows through the glass. The pack requires no background service or Android permissions.")
        section(box,"Coverage","The catalog has ${format.format(totals.getInt("components"))} component mappings. Installed coverage uses exact launcher activities visible to this profile.")
        box.addView(action("GitHub repository") { browse(repo) })
        box.addView(action("Open-source notices") { license("THIRD_PARTY_NOTICES.md") })
        for (file in assets.list("licenses").orEmpty().filter { it != "THIRD_PARTY_NOTICES.md" && (it.endsWith(".txt") || it.endsWith(".md")) }) {
            box.addView(action(file.substringBeforeLast('.')) { license(file) })
        }
    }
    private fun license(file: String) {
        val text=assets.open("licenses/"+file).bufferedReader().use { it.readText() }
        val view=label(text,14).apply { setPadding(dp(18),dp(12),dp(18),dp(12)); setTextIsSelectable(true) }
        AlertDialog.Builder(this).setTitle(file).setView(ScrollView(this).apply { addView(view) })
            .setPositiveButton("Close",null).show()
    }
    private fun browse(url:String) {
        try { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch (_:ActivityNotFoundException) { message("No browser is available.") }
    }
}
