package io.github.vadinyt.liquidicons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal class StudioStore(context: Context) {
    private val prefs=context.getSharedPreferences("studio",Context.MODE_PRIVATE)
    private val folder=File(context.filesDir,"variants").apply { mkdirs() }
    fun favorites(): Set<String> = prefs.getStringSet("favorites",emptySet()).orEmpty().toSet()
    fun toggle(key: String) {
        val set=favorites().toMutableSet(); if(!set.add(key))set.remove(key)
        prefs.edit().putStringSet("favorites",set).apply()
    }
    fun preset(): GlassPreset=runCatching { GlassPreset.read(JSONObject(prefs.getString("preset","{}")!!)) }.getOrDefault(GlassPreset())
    fun save(p: GlassPreset) { prefs.edit().putString("preset",p.json().toString()).apply() }
    fun named(): JSONObject=runCatching { JSONObject(prefs.getString("named","{}")!!) }.getOrDefault(JSONObject())
    fun saveNamed(name:String,p:GlassPreset) { val n=named();require(name.isNotBlank()&&name.length<=50&&(n.has(name)||n.length()<100));n.put(name,p.json());prefs.edit().putString("named",n.toString()).apply() }
    fun backup()=JSONObject().put("format",1).put("preset",preset().json()).put("favorites",JSONArray(favorites().sorted())).put("named",named())
    fun restore(j:JSONObject) {
        require(j.optInt("format")==1)
        val preset=GlassPreset.read(j.getJSONObject("preset"))
        val arr=j.getJSONArray("favorites");require(arr.length()<=25000)
        val names=(0 until arr.length()).map { arr.getString(it).also { k->require(k.matches(Regex("li_[a-z0-9_]+"))) } }.toSet()
        val n=j.optJSONObject("named")?:JSONObject();require(n.length()<=100)
        for(k in n.keys()) { require(k.length in 1..50);GlassPreset.read(n.getJSONObject(k)) }
        prefs.edit().putString("preset",preset.json().toString()).putStringSet("favorites",names).putString("named",n.toString()).apply()
    }
    fun variants():List<File> = folder.listFiles()?.filter { it.isFile&&it.name.endsWith(".png") }?.sortedByDescending { it.lastModified() }.orEmpty()
    fun variant(key:String,b:Bitmap):File {
        val safe=key.replace(Regex("[^A-Za-z0-9_-]"),"_").take(100)
        require(variants().size<300) {"Variant limit reached"}
        val f=File.createTempFile(safe.ifBlank {"icon"}.padEnd(3,'_')+"-", ".png",folder)
        try { f.outputStream().use { check(b.compress(Bitmap.CompressFormat.PNG,100,it)) };return f }
        catch(e:Exception) { f.delete();throw e }
    }
    fun readVariant(f:File):Bitmap=BitmapFactory.decodeFile(f.absolutePath)?:error("Invalid variant")
}
