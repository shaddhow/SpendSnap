package com.example.expensetracker

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import kotlin.math.abs

class ProfileFragment : Fragment() {

    private lateinit var ivProfileImage: ImageView
    private lateinit var tvProfileInitials: TextView
    private lateinit var tvProfileName: TextView
    private lateinit var tvAccountStatus: TextView
    private lateinit var btnRemovePhoto: TextView
    private lateinit var tvStatTxCount: TextView
    private lateinit var tvStatBudgetUsed: TextView
    private lateinit var tvStatNetBalance: TextView
    private lateinit var layoutGuestCloudCard: View
    private lateinit var layoutSignedInCloudCard: View
    private lateinit var btnProfileGoogleSignIn: MaterialButton
    private lateinit var rowCloudSync: View
    private lateinit var rowLogOut: View
    private lateinit var dividerLogOut: View

    private fun saveCroppedAvatar(bitmap: Bitmap) {
        val file = File(requireContext().filesDir, "profile_avatar.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        val uriString = Uri.fromFile(file).toString()
        UserManager.saveProfileImageUri(requireContext(), uriString)
        updateProfileAvatar(uriString)
        CloudSyncManager.saveProfilePhoto(bitmap)
        AppFeedback.show(requireActivity(), "Profile picture updated", AppFeedback.Tone.SUCCESS)
    }

    private fun removeProfilePhoto() {
        UserManager.saveProfileImageUri(requireContext(), null)
        File(requireContext().filesDir, "profile_avatar.jpg").delete()
        updateProfileAvatar(null)
        CloudSyncManager.clearProfilePhoto()
        AppFeedback.show(requireActivity(), "Photo removed")
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && isAdded) {
            val decoded = SnapImageUtils.decodeBitmap(requireContext(), uri)
            if (decoded != null) {
                AppDialogs.showPhotoCropDialog(requireContext(), decoded) { cropped ->
                    if (isAdded) saveCroppedAvatar(cropped)
                }
            } else {
                val savedUri = persistPickedImage(uri) ?: uri.toString()
                UserManager.saveProfileImageUri(requireContext(), savedUri)
                updateProfileAvatar(savedUri)
                AppFeedback.show(requireActivity(), "Profile picture updated", AppFeedback.Tone.SUCCESS)
            }
        }
    }

    private val takePhotoLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null && isAdded) {
            AppDialogs.showPhotoCropDialog(requireContext(), bitmap) { cropped ->
                if (isAdded) saveCroppedAvatar(cropped)
            }
        }
    }

    private val requestCameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && isAdded) {
            takePhotoLauncher.launch(null)
        } else if (isAdded) {
            AppFeedback.show(requireActivity(), "Camera permission denied", AppFeedback.Tone.ERROR)
        }
    }

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            AuthManager.handleSignInResult(
                context = requireContext(),
                data = result.data,
                onSuccess = { user ->
                    val name = UserManager.getUserName(requireContext()).ifEmpty { user.displayName ?: "" }
                    tvProfileName.text = name.ifEmpty { "Guest" }
                    updateInitials(name)
                    updateAuthUI()
                    AppFeedback.show(requireActivity(), "Signed in! Syncing data...", AppFeedback.Tone.SUCCESS)
                    CloudSyncManager.syncNow(requireContext()) { ok, msg ->
                        if (isAdded) {
                            refreshStats()
                            if (ok) {
                                (activity as? MainActivity)?.showBanner(
                                    MainActivity.BannerTone.SUCCESS,
                                    "Backup complete",
                                    msg
                                )
                            } else {
                                AppFeedback.show(requireActivity(), msg, AppFeedback.Tone.ERROR)
                            }
                        }
                    }
                },
                onError = { msg ->
                    if (isAdded) AppFeedback.show(requireActivity(), msg, AppFeedback.Tone.ERROR)
                }
            )
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.applySystemBarInsets()
        (activity as? MainActivity)?.attachNavAutoHide(view)

        ivProfileImage = view.findViewById(R.id.ivProfileImage)
        tvProfileInitials = view.findViewById(R.id.tvProfileInitials)
        tvProfileName = view.findViewById(R.id.tvProfileName)
        tvAccountStatus = view.findViewById(R.id.tvAccountStatus)
        btnRemovePhoto = view.findViewById(R.id.btnRemovePhoto)
        tvStatTxCount = view.findViewById(R.id.tvStatTxCount)
        tvStatBudgetUsed = view.findViewById(R.id.tvStatBudgetUsed)
        tvStatNetBalance = view.findViewById(R.id.tvStatNetBalance)
        layoutGuestCloudCard = view.findViewById(R.id.layoutGuestCloudCard)
        layoutSignedInCloudCard = view.findViewById(R.id.layoutSignedInCloudCard)
        btnProfileGoogleSignIn = view.findViewById(R.id.btnProfileGoogleSignIn)
        rowCloudSync = view.findViewById(R.id.rowCloudSync)
        rowLogOut = view.findViewById(R.id.rowLogOut)
        dividerLogOut = view.findViewById(R.id.dividerLogOut)
        ivProfileImage.clipToOutline = true

        val fabChangePhoto = view.findViewById<FloatingActionButton>(R.id.fabChangePhoto)
        val rowProfileNameHeader = view.findViewById<View>(R.id.rowProfileNameHeader)
        val rowSettings = view.findViewById<View>(R.id.rowSettings)

        // Populate current user info
        val currentName = UserManager.getUserName(requireContext())
        tvProfileName.text = currentName.ifEmpty { "Guest" }
        updateProfileAvatar(UserManager.getProfileImageUri(requireContext()))
        updateAuthUI()
        refreshStats()

        rowProfileNameHeader.setOnClickListener {
            HapticHelper.tap(rowProfileNameHeader)
            showEditNameDialog()
        }

        fabChangePhoto.setOnClickListener {
            HapticHelper.tap(fabChangePhoto)
            val hasPhoto = !UserManager.getProfileImageUri(requireContext()).isNullOrEmpty()
            AppDialogs.showPhotoOptionsSheet(
                context = requireContext(),
                hasPhoto = hasPhoto,
                onTakePhoto = { handleTakePhoto() },
                onChooseGallery = { pickImageLauncher.launch("image/*") },
                onRemovePhoto = { removeProfilePhoto() }
            )
        }

        btnRemovePhoto.setOnClickListener {
            HapticHelper.tap(btnRemovePhoto)
            removeProfilePhoto()
        }

        btnProfileGoogleSignIn.setOnClickListener {
            HapticHelper.tap(btnProfileGoogleSignIn)
            googleSignInLauncher.launch(AuthManager.signInIntent(requireActivity()))
        }

        rowCloudSync.setOnClickListener {
            HapticHelper.tap(rowCloudSync)
            AppFeedback.show(requireActivity(), "Syncing with cloud...")
            CloudSyncManager.syncNow(requireContext()) { ok, msg ->
                if (isAdded) {
                    refreshStats()
                    if (ok) {
                        (activity as? MainActivity)?.showBanner(
                            MainActivity.BannerTone.SUCCESS,
                            "Backup complete",
                            msg
                        )
                    } else {
                        AppFeedback.show(
                            requireActivity(),
                            msg,
                            AppFeedback.Tone.ERROR,
                            actionLabel = "RETRY",
                            onAction = { rowCloudSync.performClick() }
                        )
                    }
                }
            }
        }

        rowLogOut.setOnClickListener {
            HapticHelper.tap(rowLogOut)
            confirmLogOut()
        }

        rowSettings.setOnClickListener {
            HapticHelper.tap(rowSettings)
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        if (isAdded) {
            refreshStats()
            updateAuthUI()
        }
    }

    private fun handleTakePhoto() {
        val granted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            takePhotoLauncher.launch(null)
        } else {
            AppDialogs.showPermissionDialog(
                context = requireContext(),
                iconRes = R.drawable.ic_camera,
                title = "Allow camera access?",
                message = "SpendSnap uses the camera only to take your profile photo. Photos stay on this device.",
                onAllow = {
                    requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            )
        }
    }

    private fun showEditNameDialog() {
        AppDialogs.showEditNameDialog(
            context = requireContext(),
            currentName = UserManager.getUserName(requireContext())
        ) { updatedName ->
            UserManager.saveUserName(requireContext(), updatedName)
            tvProfileName.text = updatedName
            updateInitials(updatedName)
            CloudSyncManager.saveProfile(updatedName, UserManager.getMonthlyBudget(requireContext()))
            AppFeedback.show(requireActivity(), "Changes saved", AppFeedback.Tone.SUCCESS)
        }
    }

    private fun refreshStats() {
        val transactions = TransactionRepository.getAll(requireContext())
        tvStatTxCount.text = transactions.size.toString()

        val now = Calendar.getInstance()
        val m = now.get(Calendar.MONTH)
        val y = now.get(Calendar.YEAR)
        val cal = Calendar.getInstance()
        var totalIncome = 0L
        var totalExpense = 0L
        var monthExpense = 0L
        for (tx in transactions) {
            if (tx.isIncome) {
                totalIncome += tx.amount
            } else {
                totalExpense += tx.amount
                cal.timeInMillis = tx.timeMillis
                if (cal.get(Calendar.MONTH) == m && cal.get(Calendar.YEAR) == y) {
                    monthExpense += tx.amount
                }
            }
        }

        val budget = UserManager.getEffectiveMonthlyBudget(requireContext(), transactions)
        val usedPercent = UserManager.resolveBudgetUsagePct(monthExpense, budget)
        tvStatBudgetUsed.text = "$usedPercent%"

        val net = totalIncome - totalExpense
        tvStatNetBalance.text = if (net < 0) "− ${Format.taka(abs(net))}" else Format.taka(net)
    }

    private fun updateAuthUI() {
        val user = AuthManager.currentUser()
        if (user != null) {
            val email = user.email ?: "Connected"
            tvAccountStatus.text = "$email · Cloud Sync On"
            layoutGuestCloudCard.visibility = View.GONE
            layoutSignedInCloudCard.visibility = View.VISIBLE
            rowLogOut.visibility = View.VISIBLE
            dividerLogOut.visibility = View.VISIBLE
        } else {
            tvAccountStatus.text = "Offline Mode · Guest"
            layoutGuestCloudCard.visibility = View.VISIBLE
            layoutSignedInCloudCard.visibility = View.GONE
            rowLogOut.visibility = View.GONE
            dividerLogOut.visibility = View.GONE
        }
    }

    private fun confirmLogOut() {
        AppDialogs.showLogOutDialog(requireContext()) {
            HapticHelper.confirm(rowLogOut)
            val appCtx = requireContext().applicationContext
            AuthManager.signOut(appCtx) {
                UserManager.clearAllSessionData(appCtx)
                UserManager.setFirstTimeRequired(appCtx)
                if (!isAdded) return@signOut
                val intent = Intent(requireContext(), WelcomeActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                requireActivity().finish()
            }
        }
    }

    private fun persistPickedImage(uri: Uri): String? {
        return try {
            val file = File(requireContext().filesDir, "profile_avatar.jpg")
            requireContext().contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            Uri.fromFile(file).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun updateProfileAvatar(uriString: String?) {
        val name = UserManager.getUserName(requireContext())
        if (!uriString.isNullOrEmpty()) {
            try {
                ivProfileImage.setImageURI(null)
                ivProfileImage.setImageURI(Uri.parse(uriString))
                ivProfileImage.visibility = View.VISIBLE
                tvProfileInitials.visibility = View.GONE
                btnRemovePhoto.visibility = View.VISIBLE
                return
            } catch (_: Exception) {
            }
        }

        ivProfileImage.visibility = View.GONE
        tvProfileInitials.visibility = View.VISIBLE
        btnRemovePhoto.visibility = View.GONE
        updateInitials(name)
    }

    private fun updateInitials(name: String) {
        val initials = name.split(" ")
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
        tvProfileInitials.text = initials.ifEmpty { "SS" }
    }
}
