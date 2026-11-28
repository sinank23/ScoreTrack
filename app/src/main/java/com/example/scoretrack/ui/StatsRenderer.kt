package com.example.scoretrack.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.scoretrack.R
import com.example.scoretrack.model.StatGroup
import com.example.scoretrack.model.StatLine

// İstatistik sekmesini çizer:
//            Toplam Şut
//   13   [■■■■■■■■|■■■■■■■■]   13
object StatsRenderer {

    // Kadro sahasındaki renklerle aynı: ev sahibi kırmızı, deplasman mavi
    private val AWAY_COLOR = Color.parseColor("#1565C0")

    fun render(container: LinearLayout, groups: List<StatGroup>, homeName: String, awayName: String) {
        val context = container.context

        // En üstte takım adları
        container.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), 0)
            addView(teamLabel(context, homeName, Gravity.START, ContextCompat.getColor(context, R.color.accent)))
            addView(teamLabel(context, awayName, Gravity.END, AWAY_COLOR))
        })

        for (group in groups) {
            container.addView(TextView(context).apply {
                text = group.title.uppercase(java.util.Locale("tr", "TR"))
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.accent))
                gravity = Gravity.CENTER
                setPadding(0, dp(context, 20), 0, dp(context, 4))
            })
            group.lines.forEach { container.addView(statRow(context, it)) }
        }
    }

    private fun teamLabel(context: Context, name: String, gravity: Int, color: Int) = TextView(context).apply {
        text = name
        textSize = 14f
        setTypeface(null, Typeface.BOLD)
        setTextColor(color)
        this.gravity = gravity
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun statRow(context: Context, line: StatLine): View {
        val primary = ContextCompat.getColor(context, R.color.text_primary)
        val secondary = ContextCompat.getColor(context, R.color.text_secondary)
        val homeColor = ContextCompat.getColor(context, R.color.accent)
        val homeBetter = line.homeValue > line.awayValue
        val awayBetter = line.awayValue > line.homeValue

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
        }

        // İstatistiğin adı ortada
        root.addView(TextView(context).apply {
            text = line.name
            textSize = 13f
            setTextColor(secondary)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        // Değer | çubuk | değer
        val valuesRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 4), 0, 0)
        }
        valuesRow.addView(valueText(context, line.home, Gravity.START, homeBetter, primary))

        // Çubuk: iki parça, genişlikleri değerlerle orantılı
        val total = line.homeValue + line.awayValue
        val homeWeight = if (total > 0) (line.homeValue / total).toFloat() else 0.5f
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 8), 1f).apply {
                marginStart = dp(context, 8)
                marginEnd = dp(context, 8)
            }
        }
        bar.addView(barPart(context, homeColor, homeWeight, leftRounded = true))
        bar.addView(View(context).apply {   // iki rengin arasında ince boşluk
            layoutParams = LinearLayout.LayoutParams(dp(context, 2), LinearLayout.LayoutParams.MATCH_PARENT)
        })
        bar.addView(barPart(context, AWAY_COLOR, 1f - homeWeight, leftRounded = false))
        valuesRow.addView(bar)

        valuesRow.addView(valueText(context, line.away, Gravity.END, awayBetter, primary))
        root.addView(valuesRow)
        return root
    }

    private fun valueText(context: Context, value: String, gravity: Int, bold: Boolean, color: Int) =
        TextView(context).apply {
            text = value
            textSize = 15f
            setTextColor(color)
            setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
            this.gravity = gravity
            layoutParams = LinearLayout.LayoutParams(dp(context, 52), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

    private fun barPart(context: Context, color: Int, weight: Float, leftRounded: Boolean) = View(context).apply {
        val r = dp(context, 4).toFloat()
        background = GradientDrawable().apply {
            setColor(color)
            // Sadece dış köşeleri yuvarla
            cornerRadii = if (leftRounded) floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
            else floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
        }
        // Değer 0 olsa bile çok ince bir parça görünsün
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight.coerceAtLeast(0.01f))
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}