package io.github.vadinyt.liquidicons

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.util.Xml
import com.caverock.androidsvg.SVG
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import kotlin.math.*

internal data class GlassPreset(
    val face: Int = 100, val rim: Int = 100, val depth: Int = 100,
    val glyph: Int = 100, val shadow: Int = 100, val size: Int = 144
) {
    fun json() = JSONObject().put("face",face).put("rim",rim).put("depth",depth)
        .put("glyph",glyph).put("shadow",shadow).put("size",size)
    companion object {
        fun read(j: JSONObject): GlassPreset {
            fun number(k: String, default: Int, range: IntRange): Int {
                val value=j.optInt(k,default)
                require(value in range) { "Invalid "+k }
                return value
            }
            val size=j.optInt("size",144); require(size in listOf(144,256,512))
            return GlassPreset(number("face",100,0..200),number("rim",100,0..160),
                number("depth",100,0..160),number("glyph",100,70..115),
                number("shadow",100,0..160),size)
        }
    }
}

internal object StudioRenderer {
    private val allowedSvg = setOf("svg","g","path","rect","circle","ellipse","line","polyline","polygon","title","desc")
    // Bounded, local-only SVG subset. No entities, CSS, external resources or use graphs.
    fun validateSvg(bytes: ByteArray) {
        require(bytes.size in 1..524288) { "SVG is too large" }
        val text=bytes.toString(Charsets.UTF_8)
        require(!text.contains("<!") && 
            !text.contains("url(",true) && !text.contains("javascript:",true)) { "Unsupported SVG content" }
        val p=Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true)
        p.setInput(ByteArrayInputStream(bytes),"UTF-8")
        var count=0
        var rootSeen=false
        while(p.eventType!=XmlPullParser.END_DOCUMENT) {
            when(p.eventType) {
                XmlPullParser.DOCDECL,XmlPullParser.PROCESSING_INSTRUCTION -> error("SVG declarations are not supported")
                XmlPullParser.START_TAG -> {
                    require(++count<=2000 && p.depth<=32 && p.name in allowedSvg &&
                        p.namespace=="http://www.w3.org/2000/svg") { "Unsupported SVG element" }
                    if(!rootSeen){require(p.name=="svg");rootSeen=true}
                    require(p.attributeCount<=40)
                    for(i in 0 until p.attributeCount) {
                        val name=p.getAttributeName(i).lowercase()
                        val value=p.getAttributeValue(i)
                        require(name !in setOf("href","style","filter","mask","clip-path","class") &&
                            !name.startsWith("on") && !value.contains("url(",true) &&
                            p.getAttributeNamespace(i).isNullOrEmpty() &&
                            value.length <= (if(name=="d"||name=="points") 65536 else 4096)) { "Unsupported SVG attribute" }
                    }
                }
            }
            p.nextToken()
        }
        require(count>0)
    }
    fun readBytes(context: Context, uri: Uri, max: Int): ByteArray =
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out=java.io.ByteArrayOutputStream()
            val buf=ByteArray(8192)
            while(true) { val n=input.read(buf); if(n<0) break; require(out.size()+n<=max) {"File too large"}; out.write(buf,0,n) }
            out.toByteArray()
        } ?: error("Unable to read document")

    fun importMark(context: Context, uri: Uri): Bitmap {
        val bytes=readBytes(context,uri,8*1024*1024)
        val isPng=bytes.size>=8 && bytes.copyOfRange(0,8).contentEquals(byteArrayOf(-119,80,78,71,13,10,26,10))
        val image=if(isPng) {
            val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
            require(bounds.outWidth in 1..8192 && bounds.outHeight in 1..8192)
            var sample=1
            while(max(bounds.outWidth,bounds.outHeight)/sample>1024) sample*=2
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply { inSampleSize=sample; inPreferredConfig=Bitmap.Config.ARGB_8888 })
                ?: error("Invalid PNG")
        } else {
            validateSvg(bytes)
            val svg=SVG.getFromInputStream(ByteArrayInputStream(bytes))
            val pic=svg.renderToPicture(512,512)
            Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888).also { Canvas(it).drawPicture(pic) }
        }
        return cropMark(image)
    }
    fun wallpaper(context: Context, uri: Uri): Bitmap {
        val bytes=readBytes(context,uri,20*1024*1024)
        val opt=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opt)
        require(opt.outWidth in 1..16384 && opt.outHeight in 1..16384)
        var sample=1
        while(max(opt.outWidth,opt.outHeight)/sample>1600) sample*=2
        return BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply { inSampleSize=sample })
            ?: error("Invalid image")
    }
    // A native monochrome layer or an imported transparent mark can be normalized
    // without guessing its color; opaque backgrounds are explicitly rejected.
    fun cropMark(b: Bitmap): Bitmap {
        val src=IntArray(b.width*b.height); b.getPixels(src,0,b.width,0,0,b.width,b.height)
        var l=b.width;var t=b.height;var r=-1;var bottom=-1;var clear=0
        for(i in src.indices) {
            val a=Color.alpha(src[i])
            if(a<12) clear++
            if(a>=12) { val x=i%b.width;val y=i/b.width;l=min(l,x);r=max(r,x);t=min(t,y);bottom=max(bottom,y) }
            src[i]=Color.argb(a,255,255,255)
        }
        require(r>=l && bottom>=t && clear>src.size/100) { "Use a transparent symbol, not a solid background" }
        val w=r-l+1;val h=bottom-t+1
        return Bitmap.createBitmap(src,t*b.width+l,b.width,w,h,Bitmap.Config.ARGB_8888)
    }
    // Recover the central white mark from a shipped composite; this is a raster
    // approximation, not the original editable source vector.
    fun extract(b: Bitmap): Bitmap {
        val w=b.width;val h=b.height
        val p=IntArray(w*h);b.getPixels(p,0,w,0,0,w,h)
        for(i in p.indices) {
            val x=i%w;val y=i/w;val c=p[i]
            val inside=x>w*.15 && x<w*.85 && y>h*.15 && y<h*.85
            val a=if(inside) ((Color.alpha(c)*Color.red(c)/255-5)*255/250).coerceIn(0,255) else 0
            p[i]=Color.argb(a,255,255,255)
        }
        return cropMark(Bitmap.createBitmap(p,w,h,Bitmap.Config.ARGB_8888))
    }
    private fun tile()=Path().apply {
        moveTo(256f,15f);cubicTo(351f,15f,413f,15f,455f,57f);cubicTo(497f,99f,497f,161f,497f,256f)
        cubicTo(497f,351f,497f,413f,455f,455f);cubicTo(413f,497f,351f,497f,256f,497f)
        cubicTo(161f,497f,99f,497f,57f,455f);cubicTo(15f,413f,15f,351f,15f,256f)
        cubicTo(15f,161f,15f,99f,57f,57f);cubicTo(99f,15f,161f,15f,256f,15f);close()
    }
    fun render(mark: Bitmap,p: GlassPreset,size: Int=p.size): Bitmap {
        require(size in 32..512)
        val b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);val c=Canvas(b)
        c.scale(size/512f,size/512f)
        val path=tile();val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun col(white:Boolean,alpha:Float,mult:Int)=Color.argb((alpha*255*mult/100).roundToInt().coerceIn(0,255),if(white)255 else 0,if(white)255 else 0,if(white)255 else 0)
        fun layer(scale:Float,width:Float,mult:Int,stops:FloatArray,levels:List<Pair<Boolean,Float>>) {
            paint.style=if(width==0f) Paint.Style.FILL else Paint.Style.STROKE
            paint.strokeWidth=width;paint.shader=LinearGradient(15f,15f,497f,497f,levels.map { col(it.first,it.second,mult) }.toIntArray(),stops,Shader.TileMode.CLAMP)
            c.save();c.scale(scale,scale,256f,256f);c.drawPath(path,paint);c.restore()
        }
        layer(1f,0f,p.face,floatArrayOf(0f,.35f,.62f,1f),listOf(true to .028f,true to .008f,true to 0f,false to .025f))
        layer(.98f,8f,p.depth,floatArrayOf(0f,.3f,.5f,.77f,1f),listOf(true to .32f,true to .12f,false to .10f,false to .25f,true to .22f))
        layer(1f,2.6f,p.rim,floatArrayOf(0f,.25f,.49f,.72f,1f),listOf(true to .92f,true to .55f,true to .16f,false to .28f,true to .74f))
        layer(.96f,2.4f,p.depth,floatArrayOf(0f,.42f,.74f,1f),listOf(false to .24f,false to .07f,true to .12f,true to .38f))
        paint.shader=null;paint.style=Paint.Style.FILL
        val pixels=IntArray(mark.width*mark.height);mark.getPixels(pixels,0,mark.width,0,0,mark.width,mark.height)
        val longest=max(mark.width,mark.height)
        var ink=0.0;var sx=0.0;var sy=0.0;var area=0;var perimeter=0
        for(y in 0 until mark.height) for(x in 0 until mark.width) {
            val i=y*mark.width+x;val a=Color.alpha(pixels[i])/255.0
            ink+=a;sx+=x*a;sy+=y*a
            if(a>=.5) {area++
                if(x==0||Color.alpha(pixels[i-1])<128) perimeter++
                if(x==mark.width-1||Color.alpha(pixels[i+1])<128) perimeter++
                if(y==0||Color.alpha(pixels[i-mark.width])<128) perimeter++
                if(y==mark.height-1||Color.alpha(pixels[i+mark.width])<128) perimeter++
            }
        }
        require(ink>0)
        val density=ink/pixels.size
        val extent=StudioMath.extent(density,min(mark.width,mark.height).toDouble()/longest,
            2.0*area/max(1,perimeter)/longest,p.glyph)
        val scale=(512*extent/longest).toFloat()
        val dx=StudioMath.shift((mark.width-1)/2.0,sx/ink,scale)
        val dy=StudioMath.shift((mark.height-1)/2.0,sy/ink,scale)
        val hw=mark.width*scale/2;val hh=mark.height*scale/2
        val dst=RectF(256-hw+dx,256-hh+dy,256+hw+dx,256+hh+dy)
        paint.colorFilter=PorterDuffColorFilter(Color.argb((92*p.shadow/100).coerceIn(0,255),0,0,0),PorterDuff.Mode.SRC_IN)
        c.save();c.translate(0f,3f);c.drawBitmap(mark,null,dst,paint);c.restore()
        paint.colorFilter=null;c.drawBitmap(mark,null,dst,paint)
        return b
    }
}
