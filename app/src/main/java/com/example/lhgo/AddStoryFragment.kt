package com.example.lhgo

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.lhgo.databinding.FragmentAddStoryBinding
import com.google.android.gms.tasks.Task // Import for Tasks.whenAllSuccess
import com.google.android.gms.tasks.Tasks // Import for Tasks.whenAllSuccess
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.UploadTask
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AddStoryFragment : Fragment() {

    private var _binding: FragmentAddStoryBinding? = null
    private val binding get() = _binding!!

    private lateinit var db: FirebaseFirestore
    private lateinit var storage: FirebaseStorage
    private var selectedImageUris: MutableList<Uri> = mutableListOf() // List to hold selected image URIs
    private var currentPhotoUri: Uri? = null // To hold the URI for the photo taken by camera

    private lateinit var imagePreviewAdapter: ImagePreviewAdapter // Adapter for the RecyclerView

    // 1. ActivityResultLauncher for picking MULTIPLE images from the gallery
    private val pickMultipleImagesLauncher = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            selectedImageUris.addAll(uris) // Add new URIs to the list
            imagePreviewAdapter.submitList(selectedImageUris.toList()) // Update RecyclerView adapter
        } else {
            Toast.makeText(context, "No images selected.", Toast.LENGTH_SHORT).show()
        }
    }

    // 2. ActivityResultLauncher for taking a picture with the camera
    private val takePictureLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success: Boolean ->
        if (success) {
            currentPhotoUri?.let { uri ->
                selectedImageUris.add(uri) // Add the captured image URI to the list
                imagePreviewAdapter.submitList(selectedImageUris.toList()) // Update RecyclerView adapter
            }
        } else {
            Toast.makeText(context, "Photo capture cancelled.", Toast.LENGTH_SHORT).show()
            currentPhotoUri = null // Clear temporary URI if capture failed or cancelled
        }
    }

    // 3. ActivityResultLauncher for requesting permissions (used for both gallery and camera)
    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                // If permission is granted after request, show the dialog again
                showImageSourceDialog()
            } else {
                Toast.makeText(context, "Permission denied. Cannot select/take photos.", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentAddStoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        db = FirebaseFirestore.getInstance() // Initialize Firestore
        storage = FirebaseStorage.getInstance() // Initialize Firebase Storage

        // Initialize RecyclerView and Adapter
        imagePreviewAdapter = ImagePreviewAdapter()
        binding.recyclerViewImagePreviews.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = imagePreviewAdapter
        }

        binding.buttonSaveStory.setOnClickListener {
            saveNewStory() // This now handles image upload before saving to Firestore
        }

        binding.buttonSelectImage.setOnClickListener {
            // Show a dialog to choose image source (Gallery or Camera)
            showImageSourceDialog()
        }
    }

    // Main function to save the story, handles image upload first if images are selected
    private fun saveNewStory() {
        val title = binding.editTextStoryTitle.text.toString().trim()
        val description = binding.editTextStoryDescription.text.toString().trim()

        if (title.isEmpty() || description.isEmpty()) {
            Toast.makeText(context, "Title and Description cannot be empty!", Toast.LENGTH_SHORT).show()
            return
        }

        if (selectedImageUris.isNotEmpty()) {
            // If images are selected, upload them first, then save the story
            uploadImagesAndSaveStory(title, description, selectedImageUris)
        } else {
            // If no images are selected, save the story directly with an empty list of image URLs
            saveStoryToFirestore(title, description, emptyList())
        }
    }

    // Function to handle uploading multiple images to Firebase Storage
    // Replace your existing uploadImagesAndSaveStory function with this corrected one
    private fun uploadImagesAndSaveStory(title: String, description: String, imageUris: List<Uri>) {
        if (imageUris.isEmpty()) {
            saveStoryToFirestore(title, description, emptyList())
            return
        }

        Toast.makeText(context, "Uploading images...", Toast.LENGTH_LONG).show()

        // This list will now hold the Tasks that, when complete, will give us the download URIs
        val downloadUrlTasks = mutableListOf<Task<Uri>>()

        for (uri in imageUris) {
            val fileName = UUID.randomUUID().toString() // Unique name for each image
            val imageRef = storage.reference.child("story_images/$fileName")

            // Start the upload
            val uploadTask = imageRef.putFile(uri)

            // Chain the getDownloadUrl() call to the upload task's success
            // This ensures we only try to get the download URL if the upload was successful
            val downloadUrlTask = uploadTask.continueWithTask { task ->
                if (!task.isSuccessful) {
                    // If the upload failed, propagate the exception
                    task.exception?.let { throw it }
                }
                // If upload was successful, get the download URL from the StorageReference
                imageRef.downloadUrl // This returns a Task<Uri>
            }
            downloadUrlTasks.add(downloadUrlTask) // Add this Task<Uri> to our list
        }

        // Use Tasks.whenAllSuccess to wait for ALL of these download URL tasks to complete
        Tasks.whenAllSuccess<Uri>(downloadUrlTasks)
            .addOnSuccessListener { downloadUris ->
                // This list contains all the successful download URIs (as Uri objects)
                val imageUrls = downloadUris.map { it.toString() } // Convert Uri objects to String URLs
                Log.d("AddStoryFragment", "All images uploaded. Download URLs: $imageUrls")
                saveStoryToFirestore(title, description, imageUrls) // Save story with all URLs
            }
            .addOnFailureListener { e ->
                // This catches any failure in any of the chained tasks (upload or download URL retrieval)
                Log.w("AddStoryFragment", "One or more image uploads/URL retrievals failed: ${e.message}", e)
                Toast.makeText(context, "Image upload failed: ${e.message}", Toast.LENGTH_LONG).show()
                saveStoryToFirestore(title, description, emptyList()) // Save with empty list if any upload fails
            }
    }

    // Helper function to save the Story object to Firestore
    private fun saveStoryToFirestore(title: String, description: String, imageUrls: List<String>) {
        val newStory = Story(
            title = title,
            description = description,
            imageUrls = imageUrls, // Now a list of URLs
            author = "Current User",
            timestamp = System.currentTimeMillis(),
            isCurated = false
        )

        val storiesCollection = db.collection("stories")
        storiesCollection.add(newStory)
            .addOnSuccessListener { documentReference ->
                Log.d("AddStoryFragment", "New story added with ID: ${documentReference.id}")
                Toast.makeText(context, "Story saved successfully!", Toast.LENGTH_SHORT).show()
                parentFragmentManager.popBackStack() // Go back to StoriesFragment
            }
            .addOnFailureListener { e ->
                Log.w("AddStoryFragment", "Error adding new story to Firestore", e)
                Toast.makeText(context, "Error saving story: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    // Shows a dialog for the user to choose between Gallery or Camera
    private fun showImageSourceDialog() {
        val options = arrayOf("Choose from Gallery", "Take Photo")
        AlertDialog.Builder(requireContext())
            .setTitle("Add Photo")
            .setItems(options) { dialog, which ->
                when (which) {
                    0 -> requestGalleryPermissionAndPickImage() // Choose from Gallery
                    1 -> requestCameraPermissionAndTakePicture() // Take Photo
                }
            }
            .show()
    }

    // Handles gallery permission request and launches gallery picker
    private fun requestGalleryPermissionAndPickImage() {
        val permission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        when {
            ContextCompat.checkSelfPermission(requireContext(), permission) == PackageManager.PERMISSION_GRANTED -> {
                // Permission already granted, launch the multiple image picker
                pickMultipleImagesLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
            shouldShowRequestPermissionRationale(permission) -> {
                Toast.makeText(context, "We need permission to access your photos to select an image.", Toast.LENGTH_LONG).show()
                requestPermissionLauncher.launch(permission)
            }
            else -> {
                requestPermissionLauncher.launch(permission)
            }
        }
    }

    // Handles camera permission request and launches camera
    private fun requestCameraPermissionAndTakePicture() {
        val permission = Manifest.permission.CAMERA

        when {
            ContextCompat.checkSelfPermission(requireContext(), permission) == PackageManager.PERMISSION_GRANTED -> {
                launchCamera()
            }
            shouldShowRequestPermissionRationale(permission) -> {
                Toast.makeText(context, "We need camera permission to take a photo.", Toast.LENGTH_LONG).show()
                requestPermissionLauncher.launch(permission)
            }
            else -> {
                requestPermissionLauncher.launch(permission)
            }
        }
    }

    // Launches the camera app
    private fun launchCamera() {
        val photoFile: File? = try {
            createImageFile()
        } catch (ex: IOException) {
            Toast.makeText(context, "Error creating image file.", Toast.LENGTH_SHORT).show()
            null
        }

        photoFile?.also {
            currentPhotoUri = FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.fileprovider", // THIS MUST MATCH AndroidManifest.xml provider authority
                it
            )
            takePictureLauncher.launch(currentPhotoUri)
        }
    }

    // Helper for creating a temporary file for camera output
    @Throws(IOException::class)
    private fun createImageFile(): File {
        // Create an image file name
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        // Use getExternalFilesDir(Environment.DIRECTORY_PICTURES) for app-specific private storage
        val storageDir: File? = requireContext().getExternalFilesDir(Environment.DIRECTORY_PICTURES)
        return File.createTempFile(
            "JPEG_${timeStamp}_", /* prefix */
            ".jpg", /* suffix */
            storageDir /* directory */
        ).apply {
            // This 'this' refers to the File instance created
            // currentPhotoPath = absolutePath // Useful for debugging, but not directly used here
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

// =================================================================================================
// RecyclerView Adapter and DiffUtil for Image Previews
// You can put these in a separate file (e.g., ImagePreviewAdapter.kt) for better organization
// but for simplicity, they are included here.
// =================================================================================================

class UriDiffCallback : DiffUtil.ItemCallback<Uri>() {
    override fun areItemsTheSame(oldItem: Uri, newItem: Uri): Boolean {
        return oldItem == newItem
    }

    override fun areContentsTheSame(oldItem: Uri, newItem: Uri): Boolean {
        return oldItem == newItem
    }
}

class ImagePreviewAdapter : ListAdapter<Uri, ImagePreviewAdapter.ImageViewHolder>(UriDiffCallback()) {

    class ImageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imageView: ImageView = view.findViewById(R.id.image_preview_item)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ImageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_image_preview, parent, false)
        return ImageViewHolder(view)
    }

    override fun onBindViewHolder(holder: ImageViewHolder, position: Int) {
        val imageUri = getItem(position)
        Glide.with(holder.imageView.context)
            .load(imageUri)
            .centerCrop()
            .into(holder.imageView)
    }
}