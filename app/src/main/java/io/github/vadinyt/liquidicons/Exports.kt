package io.github.vadinyt.liquidicons

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object Exports {
    private fun newFile(context: Context, suffix: String): File {
        val folder=File(context.cacheDir,"exports").apply { mkdirs() }
        folder.listFiles()?.filter { System.currentTimeMillis()-it.lastModified()>86400000L }?.forEach { it.delete() }
        return File.createTempFile("liquid-",suffix,folder)
    }
    fun packaged(context: Context, icon: Icon): File {
        val file = newFile(context, ".png")
        val id = context.resources.getIdentifier(icon.resource, "drawable", context.packageName)
        context.resources.openRawResource(id).use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        return file
    }
    fun png(context: Context, image: Bitmap): File {
        val file=newFile(context,".png")
        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG,100,it)) }
        return file
    }
    fun coverage(context: Context, apps: List<Installed>): File {
        val file = newFile(context, ".json")
        val rows = JSONArray()
        for (app in apps) {
            rows.put(JSONObject().put("name", app.label)
                .put("package", app.component.packageName)
                .put("activity", app.component.className)
                .put("mappedIcon", app.icon?.resource ?: JSONObject.NULL))
        }
        file.writeText(JSONObject().put("format", 1).put("activities", rows).toString(2), Charsets.UTF_8)
        return file
    }
    fun request(context: Context, app: Installed, art: Artwork): File {
        val file=newFile(context,".zip")
        val metadata=JSONObject().put("name",app.label).put("package",app.component.packageName)
            .put("activity",app.component.className).put("preview","preview.png")
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("request.json"))
            zip.write(metadata.toString(2).toByteArray(Charsets.UTF_8)); zip.closeEntry()
            zip.putNextEntry(ZipEntry("preview.png"))
            check(art.raster(app.info.loadIcon(context.packageManager)).compress(Bitmap.CompressFormat.PNG,100,zip))
            zip.closeEntry()
        }
        return file
    }
}
