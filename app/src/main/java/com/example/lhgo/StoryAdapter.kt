package com.example.lhgo

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class StoryAdapter : ListAdapter<Story, StoryAdapter.StoryViewHolder>(StoryDiffCallback()) {

    class StoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val storyImageView: ImageView = itemView.findViewById(R.id.storyImageView)
        val storyTitleTextView: TextView = itemView.findViewById(R.id.storyTitleTextView)
        val storyAuthorTextView: TextView = itemView.findViewById(R.id.storyAuthorTextView)
        val storyDescriptionTextView: TextView = itemView.findViewById(R.id.storyDescriptionTextView)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StoryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_story, parent, false)
        return StoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: StoryViewHolder, position: Int) {
        val story = getItem(position)

        holder.storyTitleTextView.text = story.title ?: "No Title"
        holder.storyDescriptionTextView.text = story.description ?: "No Description"
        holder.storyAuthorTextView.text = story.author ?: "Unknown Author"

        // Safe image loading with null checks
        story.imageUrls?.let { urls ->
            if (urls.isNotEmpty()) {
                Glide.with(holder.storyImageView.context)
                    .load(urls[0])
                    .centerCrop()
                    .placeholder(R.drawable.placeholder_image)
                    .into(holder.storyImageView)
                holder.storyImageView.visibility = View.VISIBLE
            } else {
                holder.storyImageView.setImageResource(R.drawable.placeholder_image)
                holder.storyImageView.visibility = View.VISIBLE
            }
        } ?: run {
            holder.storyImageView.setImageResource(R.drawable.placeholder_image)
            holder.storyImageView.visibility = View.VISIBLE
        }
    }
}

class StoryDiffCallback : DiffUtil.ItemCallback<Story>() {
    override fun areItemsTheSame(oldItem: Story, newItem: Story): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Story, newItem: Story): Boolean {
        return oldItem == newItem
    }
}