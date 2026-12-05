package io.github.vadinyt.liquidicons

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.util.Xml
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser

data class Icon(val resource: String, val label: String, val group: String)
data class Installed(val label: String, val component: ComponentName, val info: ResolveInfo, val icon: Icon?)

class Catalog(val icons: List<Icon>, val mappings: Map<String, Icon>) {
    private val searchable = mappings.entries.groupBy({it.value.resource},{it.key})
        .mapValues { (_,keys)->keys.joinToString(" ").lowercase(java.util.Locale.ROOT) }
    fun search(query:String,category:String):List<Icon> {
        val term=query.trim().lowercase(java.util.Locale.ROOT)
        return icons.filter { (category=="All" || it.group==category) &&
            (term.isEmpty() || it.label.lowercase(java.util.Locale.ROOT).contains(term) ||
             it.resource.contains(term) || searchable[it.resource]?.contains(term)==true) }
    }

    fun scan(context: Context): List<Installed> {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        return pm.queryIntentActivities(main, 0).map { info ->
            val activity = info.activityInfo
            val component = ComponentName(activity.packageName, activity.name)
            Installed(info.loadLabel(pm).toString(), component, info, mappings[component.flattenToString()])
        }.distinctBy { it.component }.sortedBy { it.label.lowercase() }
    }

    companion object {
        fun read(context: Context): Catalog {
            val data = context.assets.open("catalog.json").bufferedReader().use { JSONArray(it.readText()) }
            val icons = (0 until data.length()).map {
                val row = data.getJSONArray(it)
                Icon(row.getString(0), row.getString(1), row.getString(2))
            }
            val byResource = icons.associateBy { it.resource }
            val mappings = mutableMapOf<String, Icon>()
            context.resources.getXml(R.xml.appfilter).use { xml ->
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.eventType == XmlPullParser.START_TAG && xml.name == "item") {
                        val raw = xml.getAttributeValue(null, "component")
                        val resource = xml.getAttributeValue(null, "drawable")
                        byResource[resource]?.let { mappings[raw.removePrefix("ComponentInfo{").removeSuffix("}")] = it }
                    }
                }
            }
            return Catalog(icons, mappings)
        }
    }
}

fun filterIcons(icons: List<Icon>, query: String, category: String): List<Icon> {
    val term = query.trim()
    return icons.filter { (category == "All" || it.group == category) &&
        (it.label.contains(term, true) || it.resource.removePrefix("li_").contains(term, true)) }
}
