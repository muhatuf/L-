package com.example.lhgo

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.lhgo.databinding.FragmentFavoritesBinding
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class FavoritesFragment : Fragment() {
    private var _binding: FragmentFavoritesBinding? = null
    private val binding get() = _binding!!
    private val favorites = mutableListOf<FavoriteItem>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFavoritesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadFavorites()
        setupRecyclerView()
    }

    private fun setupRecyclerView() {
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = FavoriteAdapter(favorites) { item ->
            // Handle item click (we'll implement this later)
        }
    }

    private fun loadFavorites() {
        val prefs = requireContext().getSharedPreferences("AppFavorites", Context.MODE_PRIVATE)
        val json = prefs.getString("saved_items", null) ?: return
        val type = object : TypeToken<List<FavoriteItem>>() {}.type
        favorites.addAll(Gson().fromJson(json, type) ?: emptyList())
    }

    companion object {
        fun addFavorite(context: Context, item: FavoriteItem) {
            val prefs = context.getSharedPreferences("AppFavorites", Context.MODE_PRIVATE)
            val current = getAllFavorites(context).toMutableList()
            if (current.none { it.itemId == item.itemId }) {
                current.add(item)
                prefs.edit().putString("saved_items", Gson().toJson(current)).apply()
            }
        }

        private fun getAllFavorites(context: Context): List<FavoriteItem> {
            val prefs = context.getSharedPreferences("AppFavorites", Context.MODE_PRIVATE)
            val json = prefs.getString("saved_items", null) ?: return emptyList()
            val type = object : TypeToken<List<FavoriteItem>>() {}.type
            return Gson().fromJson(json, type) ?: emptyList()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}