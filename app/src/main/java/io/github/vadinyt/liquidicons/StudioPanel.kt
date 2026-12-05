package io.github.vadinyt.liquidicons

import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future

internal class StudioPanel(
    private val context: MainActivity, private val art: Artwork, private val store: StudioStore,
    private val save: (String,String,()->File)->Unit,
    private val open: (String,(android.net.Uri)->Unit)->Unit,
    private val message: (String)->Unit
) {
    private val worker=Executors.newSingleThreadExecutor()
    private val main=Handler(Looper.getMainLooper())
    private var task:Future<*>?=null
    private var previewRequest:Runnable?=null
    private var generation=0
    private var preset=store.preset()
    private var mark:Bitmap?=null
    private var source:Bitmap?=null
    private var wallpaper:Bitmap?=null
    private var key="personal"
    private var title="Personal glyph"
    private var preview:ImageView?=null
    private var left:ImageView?=null
    private var background:ImageView?=null
    private var previewHost:FrameLayout?=null
    private var body:LinearLayout?=null
    private var library:Catalog?=null
    private var blur=false
    private var theme=0
    private var sizeViews=emptyList<ImageView>()
    private var status:TextView?=null
    private var gridRows:List<Pair<String,Bitmap>> = emptyList()
    private val themes=intArrayOf(0xff17191f.toInt(),0xffdedbd5.toInt(),0xff353f60.toInt())
    fun detach() {
        if(body!=null)store.save(preset)
        generation++;task?.cancel(false);previewRequest?.let(main::removeCallbacks);previewRequest=null
        preview=null;left=null;background=null;body=null;sizeViews=emptyList();status=null;previewHost=null
    }
    fun close(){detach();worker.shutdownNow();main.removeCallbacksAndMessages(null)}
    private fun ui(block:()->Unit) { main.post { if(!context.isDestroyed&&!context.isFinishing)block() } }
    private fun action(text:String,fn:()->Unit)=context.action(text,fn)
    private fun heading(text:String)=context.label(text,18,TEXT,true).apply {setPadding(0,context.dp(14),0,context.dp(6))}
    fun chooseIcon(icon:Icon, onReady:()->Unit={}) {
        worker.execute {
            runCatching { val bitmap=art.load(icon);bitmap to StudioRenderer.extract(bitmap) }.onSuccess { (b,m)->ui {
                source=b;mark=m;key=icon.resource;title=icon.label;onReady();rebuild()
            }}.onFailure {ui {message("Could not extract this glyph.")}}
        }
    }
    fun chooseInstalled(app:Installed,onReady:()->Unit={}) {
        worker.execute {
            runCatching { art.monochromeMark(app) ?: error("No monochrome layer") }.onSuccess { m->ui {
                mark=m;source=null;key=app.component.packageName;title=app.label;onReady();rebuild()
            }}.onFailure {ui {message("This app does not supply a usable monochrome icon.")}}
        }
    }
    private fun selectSource() {
        val lib=library?:return
        val edit=EditText(context).apply {hint="Search catalog";isSingleLine=true}
        val list=ListView(context)
        val box=context.column().apply {addView(edit);addView(list,-1,context.dp(300))}
        var rows=lib.icons.take(100)
        fun refresh(){rows=lib.search(edit.text.toString(),"All").take(150);list.adapter=ArrayAdapter(context,android.R.layout.simple_list_item_1,rows.map {it.label})}
        val dialog=AlertDialog.Builder(context).setTitle("Choose catalog icon").setView(box).setNegativeButton("Cancel",null).create()
        list.setOnItemClickListener {_,_,i,_->val icon=rows[i];dialog.dismiss();chooseIcon(icon)}
        edit.addTextChangedListener(object:android.text.TextWatcher{
            override fun afterTextChanged(s:android.text.Editable?){refresh()}
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
        })
        refresh();dialog.show()
    }
    private fun importGlyph()=open("*/*") { uri->
        worker.execute {runCatching {StudioRenderer.importMark(context,uri)}.onSuccess {m->ui {
            mark=m;source=null;key="imported";title="Imported symbol";rebuild()
        }}.onFailure {ui{message(it.message?:"Unsupported PNG or SVG")}}}
    }
    private fun loadWallpaper()=open("image/*") {uri->
        worker.execute {runCatching {StudioRenderer.wallpaper(context,uri)}.onSuccess {b->ui {
            wallpaper=b;updateBackground()
        }}.onFailure{ui{message("Could not open wallpaper.")}}}
    }
    private fun updateBackground(){
        background?.setImageBitmap(wallpaper)
        previewHost?.background=context.glassSurface(themes[theme],22)
        if(Build.VERSION.SDK_INT>=31) {
            background?.setRenderEffect(if(blur&&wallpaper!=null)android.graphics.RenderEffect.createBlurEffect(18f,18f,android.graphics.Shader.TileMode.CLAMP) else null)
        }
    }
    fun show(parent:LinearLayout,lib:Catalog) {
        body=parent;library=lib; preset=store.preset()
        if(mark==null) {
            val first=lib.icons.firstOrNull {it.resource=="li_liquidicons"}?:lib.icons.firstOrNull()
            if(first!=null)chooseIcon(first)
        }
        rebuild()
    }
    private fun rebuild(){
        val parent=body?:return
        parent.removeAllViews()
        parent.addView(context.label("Glass Studio",30,TEXT,true))
        parent.addView(context.label("Liquid Clear · local PNG & SVG editor",14,MUTED))
        val frame=FrameLayout(context).apply {clipToOutline=true;background=context.glassSurface(0xff17191f.toInt(),22)}
        previewHost=frame
        val bg=ImageView(context).apply {scaleType=ImageView.ScaleType.CENTER_CROP}
        background=bg;frame.addView(bg,FrameLayout.LayoutParams(-1,-1))
        val pair=LinearLayout(context).apply {gravity=Gravity.CENTER;setPadding(context.dp(8),0,context.dp(8),0)}
        fun cell(label:String):ImageView{
            val col=context.column().apply{gravity=Gravity.CENTER}
            val image=ImageView(context).apply{scaleType=ImageView.ScaleType.FIT_CENTER;contentDescription=label}
            col.addView(image,context.dp(96),context.dp(96))
            col.addView(context.label(label,12,Color.WHITE,true).apply{setShadowLayer(3f,0f,1f,Color.BLACK)})
            pair.addView(col,LinearLayout.LayoutParams(0,-2,1f));return image
        }
        left=cell("Original");preview=cell("Edited")
        frame.addView(pair,FrameLayout.LayoutParams(-1,-1));parent.addView(frame,-1,context.dp(176))
        updateBackground()
        parent.addView(context.label(title,17,TEXT,true).apply{setPadding(0,context.dp(8),0,0)})
        status=context.label("Changes affect exports only; launcher resources stay unchanged.",12,MUTED)
        parent.addView(status)
        fun buttons(vararg items:Pair<String,()->Unit>) {
            val row=LinearLayout(context)
            for((name,fn) in items)row.addView(action(name,fn),LinearLayout.LayoutParams(0,-2,1f))
            parent.addView(row)
        }
        buttons("Catalog" to {selectSource()},"Import PNG/SVG" to {importGlyph()})
        buttons("Wallpaper" to {loadWallpaper()},"Background" to {wallpaper=null;theme=(theme+1)%themes.size;updateBackground()})
        if(Build.VERSION.SDK_INT>=31)parent.addView(CheckBox(context).apply{text="Blur preview wallpaper";isChecked=blur;setOnCheckedChangeListener{_,v->blur=v;updateBackground()}})
        parent.addView(heading("Optical settings"))
        fun slider(name:String,min:Int,max:Int,value:Int,change:(Int)->Unit) {
            val row=LinearLayout(context).apply{gravity=Gravity.CENTER_VERTICAL}
            val lab=context.label("$name · $value%",14);row.addView(lab,context.dp(132),-2)
            val bar=SeekBar(context).apply{this.max=max-min;progress=value-min;contentDescription=name}
            row.addView(bar,LinearLayout.LayoutParams(0,context.dp(44),1f))
            bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s:SeekBar?,p:Int,fromUser:Boolean){if(fromUser){val v=p+min;lab.text="$name · $v%";change(v);schedule()}}
                override fun onStartTrackingTouch(s:SeekBar?){}
                override fun onStopTrackingTouch(s:SeekBar?){store.save(preset)}
            });parent.addView(row)
        }
        slider("Face",0,200,preset.face){preset=preset.copy(face=it)}
        slider("Rim",0,160,preset.rim){preset=preset.copy(rim=it)}
        slider("Depth",0,160,preset.depth){preset=preset.copy(depth=it)}
        slider("Glyph",70,115,preset.glyph){preset=preset.copy(glyph=it)}
        slider("Shadow",0,160,preset.shadow){preset=preset.copy(shadow=it)}
        parent.addView(heading("Launcher sizes"))
        val sizes=LinearLayout(context).apply{gravity=Gravity.CENTER;setBackgroundColor(0xff30384a.toInt())}
        sizeViews=listOf(32,48,64,72,96).map {px->
            val col=context.column().apply{gravity=Gravity.CENTER}
            val image=ImageView(context).apply{scaleType=ImageView.ScaleType.FIT_CENTER}
            col.addView(image,px,px)
            col.addView(context.label("$px",11,Color.WHITE))
            sizes.addView(col,LinearLayout.LayoutParams(0,context.dp(64),1f));image
        }
        parent.addView(sizes)
        parent.addView(heading("Export resolution"))
        val spinner=Spinner(context).apply{adapter=ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,listOf("144 px","256 px","512 px"));setSelection(listOf(144,256,512).indexOf(preset.size))}
        spinner.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(p:AdapterView<*>?,v:View?,i:Int,id:Long){preset=preset.copy(size=listOf(144,256,512)[i]);store.save(preset)}
            override fun onNothingSelected(p:AdapterView<*>?){}
        };parent.addView(spinner)
        parent.addView(context.label("Imported SVG is rasterized at 512 px; bundled glyph edits use a recovered 144 px mark. Exported PNGs remain static.",12,MUTED))
        buttons("Export PNG" to {export()},"Save variant" to {saveVariant()})
        buttons("Reset" to {preset=GlassPreset();store.save(preset);rebuild()},"Save preset" to {namedDialog()})
        buttons("Load preset" to {loadPreset()},"Export preset" to {val p=preset;save("LiquidIcons-preset.json","application/json"){Exports.json(context,JSONObject().put("format",1).put("preset",p.json()))}})
        buttons("Import preset" to {open("application/json"){uri->worker.execute{runCatching{
            val j=JSONObject(StudioRenderer.readBytes(context,uri,128*1024).toString(Charsets.UTF_8));require(j.optInt("format")==1);GlassPreset.read(j.getJSONObject("preset"))
        }.onSuccess{p->ui{preset=p;store.save(p);rebuild()}}.onFailure{ui{message("Invalid preset")}}}}},"Variants" to {variants()})
        parent.addView(heading("Home screen preview"))
        parent.addView(context.label("Static 4-column layout using real installed icons. No launcher settings are changed.",13,MUTED))
        parent.addView(action("Build preview") {installedGrid()})
        if(gridRows.isNotEmpty())drawGrid(parent)
        parent.addView(heading("Backup"))
        buttons("Save settings" to {val j=store.backup();save("LiquidIcons-settings.json","application/json"){Exports.json(context,j)}},"Restore settings" to {
            open("application/json"){uri->worker.execute{runCatching {JSONObject(StudioRenderer.readBytes(context,uri,1024*1024).toString(Charsets.UTF_8))}.onSuccess{j->ui{
                AlertDialog.Builder(context).setTitle("Restore settings?").setMessage("Replace presets and favorites with the selected backup. Saved image variants are not affected.")
                    .setPositiveButton("Restore"){_,_->runCatching{store.restore(j)}.onSuccess{preset=store.preset();rebuild()}.onFailure{message("Invalid backup")}}
                    .setNegativeButton("Cancel",null).show()
            }}.onFailure{ui{message("Invalid backup")}}}}
        })
        schedule()
    }
    private fun schedule(){
        val m=mark?:return
        val p=preset;val token=++generation;val original=source
        task?.cancel(false)
        previewRequest?.let(main::removeCallbacks)
        val request=Runnable {
            task=worker.submit {
                runCatching {
                    val b=StudioRenderer.render(m,p,144)
                    val old=original?:StudioRenderer.render(m,GlassPreset(),144)
                    val sizes=listOf(32,48,64,72,96).map{Bitmap.createScaledBitmap(b,it,it,true)}
                    Triple(b,old,sizes)
                }.onSuccess { (b,old,sizes)->ui {if(token==generation){
                    preview?.setImageBitmap(b);left?.setImageBitmap(old)
                    sizeViews.zip(sizes).forEach{(view,img)->view.setImageBitmap(img)}
                    val points=listOf(18 to 72,125 to 72,72 to 18,72 to 125)
                    val face=points.maxOf {Color.alpha(b.getPixel(it.first,it.second))}
                    val corner=listOf(0 to 0,143 to 0,0 to 143,143 to 143).maxOf {Color.alpha(b.getPixel(it.first,it.second))}
                    status?.text="Sampled face alpha: $face/255 · Corner alpha: $corner/255. Edits affect exports only."
                }}}.onFailure{ui{if(token==generation)status?.text="Unable to render this symbol."}}
            }
        }
        previewRequest=request;main.postDelayed(request,25)
    }
    private fun export(){
        val m=mark?:return message("Choose a glyph first.")
        val p=preset;val name=key
        save("$name-liquid-${p.size}.png","image/png"){Exports.png(context,StudioRenderer.render(m,p))}
    }
    private fun saveVariant(){
        val m=mark?:return message("Choose a glyph first.")
        val p=preset;val name=key
        worker.execute{runCatching{store.variant(name,StudioRenderer.render(m,p))}.onSuccess{ui{message("Variant saved locally.")}}.onFailure{ui{message(it.message?:"Unable to save variant")}}}
    }
    private fun namedDialog(){
        val input=EditText(context).apply{hint="Preset name";isSingleLine=true}
        AlertDialog.Builder(context).setTitle("Save preset").setView(input)
            .setPositiveButton("Save"){_,_->runCatching{store.saveNamed(input.text.toString().trim(),preset)}.onSuccess{message("Preset saved")}.onFailure{message("Choose a name of 1–50 characters")}}
            .setNegativeButton("Cancel",null).show()
    }
    private fun loadPreset(){
        val n=store.named();val keys=n.keys().asSequence().toList().sorted()
        if(keys.isEmpty())return message("No saved presets yet.")
        AlertDialog.Builder(context).setTitle("Load preset").setItems(keys.toTypedArray()){_,i->preset=GlassPreset.read(n.getJSONObject(keys[i]));store.save(preset);rebuild()}.setNegativeButton("Cancel",null).show()
    }
    private fun variants(){
        val list=store.variants()
        if(list.isEmpty())return message("No saved variants yet.")
        AlertDialog.Builder(context).setTitle("Saved variants").setItems(list.map{it.name}.toTypedArray()){_,i->
            val f=list[i];worker.execute{runCatching{store.readVariant(f)}.onSuccess{b->ui{
                val image=ImageView(context).apply{setImageBitmap(b);adjustViewBounds=true;scaleType=ImageView.ScaleType.FIT_CENTER}
                AlertDialog.Builder(context).setTitle(f.name).setView(image)
                    .setPositiveButton("Export"){_,_->save(f.name,"image/png"){Exports.png(context,b)}}
                    .setNeutralButton("Delete"){_,_->AlertDialog.Builder(context).setTitle("Delete this variant?").setPositiveButton("Delete"){_,_->f.delete();message("Variant deleted")}.setNegativeButton("Cancel",null).show()}
                    .setNegativeButton("Close",null).show()
            }}}
        }.setNegativeButton("Close",null).show()
    }
    private fun installedGrid(){
        val lib=library?:return
        val p=preset
        worker.execute{runCatching{
            lib.scan(context).take(16).mapNotNull{app->
                runCatching{
                    val m=app.icon?.let{StudioRenderer.extract(art.load(it))}?:art.monochromeMark(app)
                    app.label to if(m!=null)StudioRenderer.render(m,p,144) else art.raster(app.info.loadIcon(context.packageManager))
                }.getOrNull()
            }
        }.onSuccess{rows->ui{gridRows=rows;rebuild()}}.onFailure{ui{message("Unable to preview installed apps")}}}
    }
    private fun drawGrid(parent:LinearLayout){
        val frame=FrameLayout(context)
        frame.setBackgroundColor(themes[theme])
        wallpaper?.let {b->frame.addView(ImageView(context).apply{setImageBitmap(b);scaleType=ImageView.ScaleType.CENTER_CROP},FrameLayout.LayoutParams(-1,-1))}
        val grid=context.column().apply{setPadding(context.dp(6),context.dp(12),context.dp(6),context.dp(12))}
        gridRows.chunked(4).forEach{items->
            val row=LinearLayout(context).apply{gravity=Gravity.CENTER}
            for((name,b)in items){val col=context.column().apply{gravity=Gravity.CENTER}
                col.addView(ImageView(context).apply{setImageBitmap(b);scaleType=ImageView.ScaleType.FIT_CENTER},context.dp(52),context.dp(52))
                col.addView(context.label(name,11,Color.WHITE).apply{maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END;setShadowLayer(3f,0f,1f,Color.BLACK)})
                row.addView(col,LinearLayout.LayoutParams(0,context.dp(78),1f))
            };repeat(4-items.size){row.addView(View(context),LinearLayout.LayoutParams(0,1,1f))};grid.addView(row)
        }
        frame.addView(grid,FrameLayout.LayoutParams(-1,-2));parent.addView(frame,-1,-2)
    }
}
