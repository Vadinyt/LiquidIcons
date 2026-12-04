package io.github.vadinyt.liquidicons

import android.content.Context
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.max
import kotlin.math.roundToInt

internal class Artwork(private val context: Context) {
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val workers = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private data class Binding(val key: String, var job: Future<*>? = null)

    fun load(icon: Icon): Bitmap {
        cache.get(icon.resource)?.let { return it }
        val id = context.resources.getIdentifier(icon.resource, "drawable", context.packageName)
        return BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false })
            .also { cache.put(icon.resource, it) }
    }
    fun bind(view: ImageView, key: String, loader: () -> Bitmap) {
        val previous = view.tag as? Binding
        if (previous?.key == key) return
        previous?.job?.cancel(false)
        val binding = Binding(key)
        view.tag = binding
        view.setImageDrawable(null)
        cache.get(key)?.let { view.setImageBitmap(it); return }
        binding.job = workers.submit {
            if (Thread.currentThread().isInterrupted) return@submit
            val bitmap = runCatching { loader() }.getOrNull() ?: return@submit
            cache.put(key, bitmap)
            main.post { if (view.tag === binding) view.setImageBitmap(bitmap) }
        }
    }
    fun close() { workers.shutdownNow(); cache.evictAll(); main.removeCallbacksAndMessages(null) }

    fun raster(drawable: Drawable, size: Int = 144): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val old = Rect(drawable.bounds)
        drawable.setBounds(0,0,size,size)
        drawable.draw(Canvas(bitmap))
        drawable.bounds = old
        return bitmap
    }

    fun monochrome(app: Installed): Bitmap? {
        if (Build.VERSION.SDK_INT < 33) return null
        val icon = app.info.loadIcon(context.packageManager) as? AdaptiveIconDrawable ?: return null
        val glyph = icon.monochrome?.mutate() ?: return null
        glyph.setTint(Color.WHITE)
        val mark = raster(glyph, 288)
        val w = mark.width
        val pixels = IntArray(w*w)
        mark.getPixels(pixels,0,w,0,0,w,w)
        var left=w; var top=w; var right=-1; var bottom=-1
        for (i in pixels.indices) if (Color.alpha(pixels[i]) >= 12) {
            val x=i%w; val y=i/w
            left=minOf(left,x); top=minOf(top,y); right=maxOf(right,x); bottom=maxOf(bottom,y)
        }
        if (right < left || bottom < top) return null
        val crop=Rect(left,top,right+1,bottom+1)
        val scale=82f/max(crop.width(),crop.height())
        val halfW=crop.width()*scale/2
        val halfH=crop.height()*scale/2
        val output=BitmapFactory.decodeResource(context.resources,R.drawable.glass_plate).copy(Bitmap.Config.ARGB_8888,true)
        val canvas=Canvas(output)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val dst=RectF(72-halfW,72-halfH,72+halfW,72+halfH)
        paint.colorFilter=PorterDuffColorFilter(0x70000000,PorterDuff.Mode.SRC_IN)
        canvas.save(); canvas.translate(0f,1f); canvas.drawBitmap(mark,crop,dst,paint); canvas.restore()
        paint.colorFilter=null
        canvas.drawBitmap(mark,crop,dst,paint)
        return output
    }
}
