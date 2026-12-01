package com.example.lhgo

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
// import androidx.lifecycle.Lifecycle // Not directly used for listener in this approach, but might be needed elsewhere
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.lhgo.databinding.FragmentStoriesBinding
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration // <-- IMPORTANT: Added this import
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot

class StoriesFragment : Fragment() {

    private var _binding: FragmentStoriesBinding? = null
    private val binding get() = _binding!!

    private lateinit var db: FirebaseFirestore
    private lateinit var storyAdapter: StoryAdapter
    private var storyListenerRegistration: ListenerRegistration? = null // <-- Declare a variable for the listener registration

    companion object {
        private const val TAG = "StoriesFragment"
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentStoriesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        db = FirebaseFirestore.getInstance()

        storyAdapter = StoryAdapter()
        binding.recyclerViewStories.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = storyAdapter
        }

        binding.fabAddStory.setOnClickListener {
            findNavController().navigate(R.id.action_storiesFragment_to_addStoryFragment)
        }

        // Attach the snapshot listener and store its registration
        storyListenerRegistration = db.collection("stories")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshots: QuerySnapshot?, e: FirebaseFirestoreException? ->
                if (e != null) {
                    Log.w(TAG, "Listen failed.", e)
                    Toast.makeText(requireContext(), "Error loading stories: ${e.message}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }

                // Access binding safely because the listener might fire even after onDestroyView() is called,
                // although we're now manually removing it in onDestroyView().
                // This 'let' block adds an extra layer of safety.
                _binding?.let { currentBinding ->
                    if (snapshots != null) {
                        val storiesList = mutableListOf<Story>()
                        for (doc in snapshots.documents) {
                            val story = doc.toObject(Story::class.java)
                            story?.let {
                                it.id = doc.id
                                storiesList.add(it)
                            }
                        }
                        storyAdapter.submitList(storiesList)
                        Log.d(TAG, "Stories updated: ${storiesList.size} stories loaded.")

                        if (storiesList.isEmpty()) {
                            currentBinding.textEmptyStories.visibility = View.VISIBLE
                            currentBinding.recyclerViewStories.visibility = View.GONE
                        } else {
                            currentBinding.textEmptyStories.visibility = View.GONE
                            currentBinding.recyclerViewStories.visibility = View.VISIBLE
                        }
                    } else {
                        Log.d(TAG, "Current data: null (snapshots were null)")
                        storyAdapter.submitList(emptyList())
                        currentBinding.textEmptyStories.visibility = View.VISIBLE
                        currentBinding.recyclerViewStories.visibility = View.GONE
                    }
                }
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Crucial: Remove the listener when the view is destroyed
        // This prevents memory leaks and IllegalStateException when the fragment's view is no longer available.
        storyListenerRegistration?.remove()
        _binding = null
    }
}