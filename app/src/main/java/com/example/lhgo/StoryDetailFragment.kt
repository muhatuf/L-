package com.example.lhgo

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.navArgs
import com.example.lhgo.databinding.FragmentStoryDetailBinding
import com.google.firebase.firestore.FirebaseFirestore
import androidx.navigation.fragment.findNavController

class StoryDetailFragment : Fragment() {
    private var _binding: FragmentStoryDetailBinding? = null
    private val binding get() = _binding!!
    private lateinit var db: FirebaseFirestore
    private val args: StoryDetailFragmentArgs by navArgs()

    companion object {
        private const val TAG = "StoryDetailFragment"
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        Log.d(TAG, "onCreateView: StoryDetailFragment created!")
        _binding = FragmentStoryDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        db = FirebaseFirestore.getInstance()
        val storyId = args.storyId
        Log.d(TAG, "Received storyId: $storyId")

        if (storyId.isEmpty()) {
            Toast.makeText(requireContext(), "Story ID is missing!", Toast.LENGTH_SHORT).show()
            findNavController().popBackStack()
            return
        }
        fetchStoryDetails(storyId)
    }

    private fun fetchStoryDetails(storyId: String) {
        db.collection("stories").document(storyId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    val story = document.toObject(Story::class.java)
                    story?.let {
                        // Set your text views here (title, author etc)

                        // ===== CRITICAL VIEWPAGER2 FIX =====
                        val images = it.imageUrls ?: emptyList()
                        Log.d(TAG, "Image URLs received: ${images.joinToString()}")

                        binding.imagePager.apply {
                            adapter = ImagePagerAdapter(images).apply {
                                // Add this to check if adapter is set
                                Log.d(TAG, "Adapter item count: ${this.itemCount}")
                            }
                            offscreenPageLimit = 2 // Better for swiping
                            setCurrentItem(0, false) // Start at first image
                        }
                        // ===== END FIX =====
                    } ?: run {
                        Log.e(TAG, "Failed to parse story data")
                    }
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "Error loading story", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Firestore error", e)
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}