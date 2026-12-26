package com.custom.gtvlauncher

import android.graphics.drawable.GradientDrawable
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private val onClick: (AppItem) -> Unit,
    private val onLongClick: (AppItem) -> Unit
) : RecyclerView.Adapter<AppAdapter.AppVH>() {

    private var items: List<AppItem> = emptyList()

    fun submitList(newItems: List<AppItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_card, parent, false)
        return AppVH(view)
    }

    override fun onBindViewHolder(holder: AppVH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class AppVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardBody: FrameLayout = itemView.findViewById(R.id.cardBody)
        private val ivBanner: ImageView = itemView.findViewById(R.id.ivAppBanner)
        private val llFallback: LinearLayout = itemView.findViewById(R.id.llIconFallback)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivAppIcon)
        private val tvName: TextView = itemView.findViewById(R.id.tvAppName)
        private val tvPinBadge: TextView = itemView.findViewById(R.id.tvPinBadge)

        fun bind(app: AppItem) {
            val radiusPx = 14f * itemView.resources.displayMetrics.density
            val bg = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(app.accentColor, 0xFF141820.toInt())
            )
            bg.cornerRadius = radiusPx
            cardBody.background = bg
            cardBody.clipToOutline = true

            if (app.banner != null) {
                ivBanner.visibility = View.VISIBLE
                llFallback.visibility = View.GONE
                ivBanner.setImageDrawable(app.banner)
            } else {
                ivBanner.visibility = View.GONE
                llFallback.visibility = View.VISIBLE
                ivIcon.setImageDrawable(app.icon)
                tvName.text = app.label
            }

            tvPinBadge.visibility = if (app.isPinned) View.VISIBLE else View.GONE

            itemView.setOnClickListener { onClick(app) }
            itemView.setOnLongClickListener {
                onLongClick(app)
                true
            }
            itemView.setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
                    onLongClick(app)
                    true
                } else false
            }

            itemView.setOnFocusChangeListener { v, hasFocus ->
                val scale = if (hasFocus) 1.07f else 1.0f
                v.animate().scaleX(scale).scaleY(scale).setDuration(140).start()
                v.elevation = if (hasFocus) 14f else 2f
            }
        }
    }
}
