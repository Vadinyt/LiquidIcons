package io.github.vadinyt.liquidicons

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import kotlin.math.roundToInt

internal const val BG = 0xff101116.toInt()
internal const val CARD = 0xff20232b.toInt()
internal const val TEXT = 0xfff0f1f8.toInt()
internal const val MUTED = 0xffb5bbcc.toInt()
internal const val ACCENT = 0xffbfceff.toInt()
internal fun Context.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
internal fun Context.label(value: String, size: Int, color: Int = TEXT, bold: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
internal fun Context.surface(color: Int = CARD, radius: Int = 16) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radius).toFloat()
}
internal fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
internal fun Context.glassSurface(color:Int=CARD,radius:Int=18)=GradientDrawable(
    GradientDrawable.Orientation.TL_BR,intArrayOf(
        Color.argb(Color.alpha(color),(Color.red(color)+14).coerceAtMost(255),(Color.green(color)+14).coerceAtMost(255),(Color.blue(color)+14).coerceAtMost(255)),color
    )).apply { cornerRadius=dp(radius).toFloat();setStroke(dp(1),0x39ffffff) }
internal fun Context.action(title: String, click: () -> Unit) = Button(this).apply {
    text = title
    isAllCaps = false
    setTextColor(TEXT);textSize=13f
    minHeight=dp(44);minimumHeight=dp(44)
    setPadding(dp(7),dp(5),dp(7),dp(5))
    background=RippleDrawable(ColorStateList.valueOf(0x20ffffff),glassSurface(0xd920232b.toInt(),16),null)
    setOnClickListener { click() }
}
internal class IconGrid(private val context: Context, private val art: Artwork, private val cellSize:Int=54) : BaseAdapter() {
    var selected=emptySet<String>()
        set(value){field=value;notifyDataSetChanged()}

    var rows = emptyList<Icon>()
        set(value) { field = value; notifyDataSetChanged() }
    override fun getCount() = rows.size
    override fun getItem(position: Int) = rows[position]
    override fun getItemId(position: Int) = position.toLong()

    private class Cell(val image: ImageView, val name: TextView, val root: LinearLayout)
    private fun cell(): Cell = with(context) {
        val root = column().apply { gravity = Gravity.CENTER; setPadding(dp(2),dp(6),dp(2),dp(4)) }
        val image = ImageView(this)
        val name = label("",12).apply {
            maxLines=1; ellipsize=android.text.TextUtils.TruncateAt.END; gravity=Gravity.CENTER
        }
        root.addView(image,LinearLayout.LayoutParams(dp(cellSize),dp(cellSize)))
        root.addView(name,LinearLayout.LayoutParams(-1,dp(22)))
        return Cell(image,name,root).also { root.tag=it }
    }
    override fun getView(position: Int, old: View?, parent: ViewGroup): View {
        val cell = old?.tag as? Cell ?: cell()
        val icon=rows[position]
        cell.name.text=icon.label
        cell.root.contentDescription=icon.label
        cell.root.background=if(icon.resource in selected) context.glassSurface(0xff43516b.toInt(),14) else null
        cell.root.isActivated=icon.resource in selected
        art.bind(cell.image,icon.resource) { art.load(icon) }
        return cell.root
    }
}
internal class InstalledList(private val context: Context, private val art: Artwork, val rows: List<Installed>) : BaseAdapter() {
    override fun getCount()=rows.size
    override fun getItem(position: Int)=rows[position]
    override fun getItemId(position: Int)=position.toLong()
    private class Cell(val root: LinearLayout, val icon: ImageView, val name: TextView, val status: TextView)
    override fun getView(position: Int, old: View?, parent: ViewGroup): View {
        val cell=old?.tag as? Cell ?: with(context) {
            val root=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL; setPadding(dp(4),dp(8),dp(4),dp(8)) }
            val image=ImageView(this)
            val name=label("",16)
            val status=label("",13,MUTED)
            val texts=column().apply { setPadding(dp(12),0,0,0); addView(name); addView(status) }
            root.addView(image,dp(46),dp(46)); root.addView(texts,-1,-2)
            Cell(root,image,name,status).also { root.tag=it }
        }
        val app=rows[position]
        cell.name.text=app.label
        cell.status.text=if (app.icon==null) "Missing icon" else "Covered"
        val icon=app.icon
        if(icon!=null) art.bind(cell.icon,icon.resource) { art.load(icon) }
        else art.bind(cell.icon,"installed/"+app.component.flattenToString()) { art.raster(app.info.loadIcon(context.packageManager)) }
        return cell.root
    }
}
