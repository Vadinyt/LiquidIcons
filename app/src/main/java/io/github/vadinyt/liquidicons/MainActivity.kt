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
    private lateinit var store: StudioStore
    private lateinit var studio: StudioPanel
    private var openCallback: ((Uri)->Unit)? = null
    private var exportPreparing=false
    private var batchMode=false
    private val batchKeys=linkedSetOf<String>()
    private var gridSize=54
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
        store = StudioStore(applicationContext)
        studio = StudioPanel(this,art,store,::save,::openDocument,::message)
        val root = column().apply {
            background=GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xff141820.toInt(),BG,0xff1a2332.toInt()))
        }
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
        nav=LinearLayout(this).apply {
            setPadding(dp(6),dp(4),dp(6),dp(4))
            background=glassSurface(0xb21b222e.toInt(),22)
        }.also { root.addView(it,-1,dp(60)) }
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
    override fun onResume() {
        super.onResume()
        if(catalog!=null && page in listOf("Apps","Home") && openCallback==null && pending==null) drawPage()
    }
    override fun onDestroy() { studio.close(); art.close(); worker.shutdown(); super.onDestroy() }
    private fun ui(block: () -> Unit) = runOnUiThread { if (!isFinishing && !isDestroyed) block() }
    private fun message(text: String) = Toast.makeText(this,text,Toast.LENGTH_LONG).show()
    private fun go(target: String) {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(content.windowToken,0)
        page=target; drawPage()
        content.alpha=.86f
        content.animate().alpha(1f).setDuration(150L).start()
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
        studio.detach()
        if (Build.VERSION.SDK_INT >= 33) updateBackNavigation()
        content.removeAllViews(); nav.removeAllViews()
        for (tab in listOf("Home","Icons","Apps","Studio","Guide")) {
            val current = tab==page
            val button=action(tab) { if (!current) go(tab) }.apply {
                setTextColor(if(current) ACCENT else MUTED); textSize=14f
                background=glassSurface(if(current) 0xd9333c4b.toInt() else 0x4010151c,18)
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
            "Studio"->studio.show(scrolling(),library)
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
        heading(box,"LiquidIcons","Liquid Clear · Studio")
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
        box.addView(action("Open Glass Studio") { go("Studio") })
        box.addView(action("Favorites") { category="Favorites";go("Icons") })
        section(box,"On this device","Check the launcher activities exposed by your installed apps.")
        val coverage=label("Scanning coverage…",14,MUTED)
        box.addView(coverage)
        val current=generation
        worker.execute{runCatching{library.scan(this)}.onSuccess{apps->ui{
            if(current==generation)coverage.text=apps.count{it.icon!=null}.toString()+" / "+apps.size+" mapped · "+apps.count{it.icon==null}+" missing"
        }}.onFailure{ui{if(current==generation)coverage.text="Coverage unavailable"}}}
        box.addView(action("Check coverage") { go("Apps") })
        box.addView(action("Theme Park guide") { go("Guide") })
        box.addView(action("About & licenses") { go("About") })
        box.addView(action("Check updates on GitHub") { browse(repo+"/releases/latest") })
        box.addView(action("Icon history") { history() })
        box.addView(action("Release history on GitHub") { browse(repo+"/releases") })
    }

    private fun icons(library: Catalog) {
        heading(content,"Icons")
        val search=EditText(this).apply {
            hint="Name, package, activity or alias"; isSingleLine=true; setText(query); setSelection(text.length)
            inputType=android.text.InputType.TYPE_CLASS_TEXT
        }
        content.isFocusableInTouchMode=true
        content.addView(search,-1,dp(50))
        val groups=listOf("All","Favorites")+library.icons.map { it.group }.distinct().sorted()
        val filters=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        val picker=Spinner(this)
        picker.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,groups)
        picker.setSelection(groups.indexOf(category).coerceAtLeast(0))
        filters.addView(picker,LinearLayout.LayoutParams(0,dp(48),1f))
        val count=label("",13,MUTED)
        filters.addView(count)
        content.addView(filters)
        val batch=LinearLayout(this).apply {gravity=Gravity.CENTER_VERTICAL}
        val selection=CheckBox(this).apply { text="Select";isChecked=batchMode }
        batch.addView(selection)
        val export=action("Export ZIP") {
            val chosen=library.icons.filter{it.resource in batchKeys}
            if(chosen.isEmpty())message("Select icons first.")
            else save("LiquidIcons-selection.zip","application/zip"){Exports.batchIcons(this,chosen)}
        }
        batch.addView(export,LinearLayout.LayoutParams(0,-2,1f))
        batch.addView(action("Size") {gridSize=when(gridSize){44->54;54->66;else->44};drawPage()},LinearLayout.LayoutParams(0,-2,1f))
        content.addView(batch)
        val adapter=IconGrid(this,art,gridSize)
        adapter.selected=batchKeys.toSet()
        val grid=GridView(this).apply {
            columnWidth=dp(gridSize+24); numColumns=GridView.AUTO_FIT; stretchMode=GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing=dp(5); this.adapter=adapter; clipToPadding=false
            setOnItemClickListener { _,_,index,_->
                val icon=adapter.getItem(index)
                if(batchMode){if(!batchKeys.add(icon.resource))batchKeys.remove(icon.resource);adapter.selected=batchKeys.toSet();export.text="ZIP ("+batchKeys.size+")"}
                else showIcon(icon)
            }
            setOnItemLongClickListener { _,_,index,_->
                batchMode=true;selection.isChecked=true;batchKeys.add(adapter.getItem(index).resource)
                adapter.selected=batchKeys.toSet();export.text="ZIP ("+batchKeys.size+")";true
            }
        }
        content.addView(grid,LinearLayout.LayoutParams(-1,0,1f))
        selection.setOnCheckedChangeListener {_,checked->
            batchMode=checked
            if(!checked){batchKeys.clear();adapter.selected=emptySet();export.text="Export ZIP"}
        }
        fun filter() {
            val favorites=store.favorites()
            adapter.rows=if(category=="Favorites") library.search(query,"All").filter{it.resource in favorites}
                else library.search(query,category)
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
        val bulk=LinearLayout(this)
        val requests=action("Missing ZIP"){}.apply{isEnabled=false}
        val generate=action("Generate PNGs"){}.apply{isEnabled=false}
        bulk.addView(requests,LinearLayout.LayoutParams(0,-2,1f))
        bulk.addView(generate,LinearLayout.LayoutParams(0,-2,1f));content.addView(bulk)
        content.addView(action("Refresh installed apps"){drawPage()})
        val list=ListView(this)
        content.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        val current=generation
        worker.execute {
            runCatching { library.scan(this) }.onSuccess { apps -> ui {
                if (generation!=current) return@ui
                val covered=apps.count { it.icon!=null }
                exportCoverage.isEnabled=true
                val missing=apps.filter{it.icon==null}
                requests.isEnabled=missing.isNotEmpty()
                generate.isEnabled=missing.isNotEmpty()&&Build.VERSION.SDK_INT>=33
                requests.setOnClickListener {
                    AlertDialog.Builder(this).setTitle("Export missing icon requests?")
                        .setMessage("The ZIP includes "+missing.size+" app identifiers and available installed-icon previews. It stays local until you share it.")
                        .setPositiveButton("Export"){_,_->save("LiquidIcons-requests.zip","application/zip"){Exports.batchRequests(this,missing,art)}}
                        .setNegativeButton("Cancel",null).show()
                }
                generate.setOnClickListener {
                    AlertDialog.Builder(this).setTitle("Generate missing icons?")
                        .setMessage("Only apps providing a usable monochrome adaptive icon can be generated. The ZIP lists generated and unavailable activities. Apply PNGs manually.")
                        .setPositiveButton("Generate"){_,_->save("LiquidIcons-generated.zip","application/zip"){Exports.generated(this,missing,art)}}
                        .setNegativeButton("Cancel",null).show()
                }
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
                val box=column().apply {setPadding(dp(12),0,dp(12),0)}
                box.addView(preview(bitmap))
                val favorite=action(if(icon.resource in store.favorites())"Remove favorite" else "Add favorite"){}
                favorite.setOnClickListener {store.toggle(icon.resource);favorite.text=if(icon.resource in store.favorites())"Remove favorite" else "Add favorite"}
                box.addView(favorite)
                AlertDialog.Builder(this).setTitle(icon.label).setView(box)
                    .setPositiveButton("Export PNG") { _,_-> save(icon.resource+".png","image/png") { Exports.packaged(this,icon) } }
                    .setNeutralButton("Edit in Studio"){_,_->studio.chooseIcon(icon){go("Studio")}}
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
                if(generated!=null) {
                    var shown:AlertDialog?=null
                    box.addView(action("Edit in Studio"){shown?.dismiss();studio.chooseInstalled(app){go("Studio")}})
                    dialog.setNeutralButton("Export PNG") { _,_-> save(app.component.packageName+".png","image/png") { Exports.png(this,generated) } }
                    shown=dialog.show()
                } else dialog.show()
            } }.onFailure { ui { message("The app icon is no longer available.") } }
        }
    }
    @Suppress("DEPRECATION")
    private fun openDocument(mime:String,callback:(Uri)->Unit) {
        if(openCallback!=null||pending!=null||exportPreparing)return message("Another document operation is active.")
        openCallback=callback
        try {startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime),702)}
        catch(_:ActivityNotFoundException){openCallback=null;message("No document picker is available.")}
    }
    @Suppress("DEPRECATION")
    private fun save(name: String,mime: String,create: ()->File) {
        if(exportPreparing||pending!=null||openCallback!=null)return message("Another document operation is active.")
        exportPreparing=true
        worker.execute {
            runCatching(create).onSuccess { file -> ui {
                exportPreparing=false
                pending=file
                val intent=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(mime).putExtra(Intent.EXTRA_TITLE,name)
                try { startActivityForResult(intent,701) }
                catch (_:ActivityNotFoundException) { pending=null; file.delete(); message("No document picker is available.") }
            } }.onFailure { ui { exportPreparing=false;message("Could not prepare the export.") } }
        }
    }
    @Deprecated("Platform document-picker callback")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==702){
            val callback=openCallback;openCallback=null
            if(resultCode==RESULT_OK)data?.data?.let{callback?.invoke(it)}
            return
        }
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

    private fun history() {
        runCatching{
            val rows=assets.open("icon-history.json").bufferedReader().use{org.json.JSONArray(it.readText())}
            val box=column().apply{setPadding(dp(16),dp(10),dp(16),dp(10))}
            for(i in rows.length()-1 downTo 0){
                val row=rows.getJSONObject(i)
                box.addView(label(row.getString("version")+" · "+row.getInt("unique")+" assets",18,TEXT,true))
                box.addView(label("+"+row.getInt("added_count")+" picker resources · "+row.getInt("removed_count")+" removed/renamed",13,MUTED))
                val added=row.getJSONArray("added")
                if(added.length()>0)box.addView(label((0 until added.length()).joinToString(" · "){added.getJSONObject(it).getString("label")},14))
                box.addView(View(this),-1,dp(12))
            }
            box.addView(label("Computed from the actual shipped catalogs. Deduplication may rename a resource without removing an app mapping.",12,MUTED))
            AlertDialog.Builder(this).setTitle("Icon history").setView(ScrollView(this).apply{addView(box)})
                .setPositiveButton("Close",null).show()
        }.onFailure{message("Could not read the icon history")}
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
        section(box,"Transparency troubleshooting","Use Studio to preview the original and edited PNGs on the same wallpaper. If the launcher appears hazier, reset Theme Park color, shape and effects, then rebuild the theme. The pack cannot read or change private Theme Park settings.")
        box.addView(action("Launch Theme Park") {
            val intent=packageManager.getLaunchIntentForPackage("com.samsung.android.themedesigner")
            if(intent!=null)runCatching{startActivity(intent)}.onFailure{message("Open Good Lock and select Theme Park.")}
            else message("Open Good Lock and select Theme Park.")
        })
        box.addView(action("Open Studio") {go("Studio")})
        box.addView(action("Open icon requests") { browse(repo+"/issues/new?template=icon-request.yml") })
        section(box,"Licensed artwork","Download SVG symbols from the source project, verify the license and import the file locally. Keep required notices when sharing modified artwork.")
        box.addView(action("Lawnicons sources") {browse("https://github.com/LawnchairLauncher/lawnicons")})
        box.addView(action("Phosphor sources") {browse("https://github.com/phosphor-icons/core")})
        box.addView(action("Lucide sources") {browse("https://lucide.dev/icons/")})
    }

    private fun about() {
        val box=scrolling()
        heading(box,"About","LiquidIcons · "+packageManager.getPackageInfo(packageName,0).versionName)
        section(box,"Liquid Clear","The launcher draws static transparent PNGs. Your wallpaper shows through the glass. The pack requires no background service or Android permissions.")
        section(box,"Coverage","The catalog has ${format.format(totals.getInt("components"))} component mappings. Installed coverage uses exact launcher activities visible to this profile.")
        box.addView(action("GitHub repository") { browse(repo) })
        box.addView(action("Latest version & downloads") {browse(repo+"/releases/latest")})
        box.addView(action("Obtainium setup") {browse("https://github.com/ImranR98/Obtainium")})
        box.addView(action("Copy repository URL") {
            (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("LiquidIcons",repo))
            message("Repository URL copied")
        })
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
