package com.custom.gtvlauncher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import java.util.Locale

class MovieAdapter(
    private val scope: CoroutineScope,
    private val onFocused: (MediaItem) -> Unit,
    private val onClick: (MediaItem) -> Unit
) : RecyclerView.Adapter<MovieAdapter.MovieVH>() {

    private var items: List<MediaItem> = emptyList()

    fun submitList(newItems: List<MediaItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MovieVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_movie_card, parent, false)
        return MovieVH(view)
    }

    override fun onBindViewHolder(holder: MovieVH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class MovieVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val movieCardBody: FrameLayout = itemView.findViewById(R.id.movieCardBody)
        private val ivPoster: ImageView = itemView.findViewById(R.id.ivPoster)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvMovieTitle)
        private val tvRating: TextView = itemView.findViewById(R.id.tvMovieRating)

        fun bind(item: MediaItem) {
            movieCardBody.clipToOutline = true
            tvTitle.text = item.title
            val formattedRating = String.format(Locale.US, "%.1f", item.rating)
            tvRating.text = "★ $formattedRating ${if (item.year.isNotBlank()) "• ${item.year}" else ""}"
            SimpleImageLoader.load(scope, item.posterUrl, ivPoster)

            itemView.setOnClickListener { onClick(item) }
            itemView.setOnFocusChangeListener { v, hasFocus ->
                val scale = if (hasFocus) 1.07f else 1.0f
                v.animate().scaleX(scale).scaleY(scale).setDuration(140).start()
                v.elevation = if (hasFocus) 14f else 2f
                if (hasFocus) onFocused(item)
            }
        }
    }
}
