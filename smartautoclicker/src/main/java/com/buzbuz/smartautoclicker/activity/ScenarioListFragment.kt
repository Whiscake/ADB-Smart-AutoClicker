/*
 * Copyright (C) 2022 Nain57
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; If not, see <http://www.gnu.org/licenses/>.
 */
package com.buzbuz.smartautoclicker.activity

import android.content.DialogInterface
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.View.OnAttachStateChangeListener
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.SeekBar
import android.widget.Toast

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.content.ContextCompat.getSystemService
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.activity.PermissionsDialogFragment.Companion.FRAGMENT_TAG_PERMISSION_DIALOG
import com.buzbuz.smartautoclicker.activity.backup.BackupDialogFragment
import com.buzbuz.smartautoclicker.activity.backup.BackupDialogFragment.Companion.FRAGMENT_TAG_BACKUP_DIALOG
import com.buzbuz.smartautoclicker.activity.library.LibraryDialogFragment
import com.buzbuz.smartautoclicker.activity.library.LibraryDialogFragment.Companion.FRAGMENT_TAG_LIBRARY_DIALOG
import com.buzbuz.smartautoclicker.activity.library.PostDialogFragment
import com.buzbuz.smartautoclicker.activity.library.CreatorDialogFragment
import com.buzbuz.smartautoclicker.activity.library.activeCreator
import com.buzbuz.smartautoclicker.activity.library.creator
import com.buzbuz.smartautoclicker.activity.library.isCreatorModeOn
import com.buzbuz.smartautoclicker.activity.library.setCreatorModeOn
import com.buzbuz.smartautoclicker.activity.library.creatorCode
import com.buzbuz.smartautoclicker.activity.library.parseCreatorCode
import com.buzbuz.smartautoclicker.activity.library.setCreatorCode
import com.buzbuz.smartautoclicker.activity.news.BadgeDrawable
import com.buzbuz.smartautoclicker.activity.news.NewsDialogFragment
import com.buzbuz.smartautoclicker.activity.news.NewsDialogFragment.Companion.FRAGMENT_TAG_NEWS_DIALOG
import com.buzbuz.smartautoclicker.activity.news.RemoteStatus
import com.buzbuz.smartautoclicker.activity.news.Tutorial
import com.buzbuz.smartautoclicker.activity.news.areNotificationsEnabled
import com.buzbuz.smartautoclicker.activity.news.consumeNewVersion
import com.buzbuz.smartautoclicker.activity.news.consumeReleaseNotice
import com.buzbuz.smartautoclicker.activity.news.isFreshInstall
import com.buzbuz.smartautoclicker.baseui.dialog.setCustomTitle
import com.buzbuz.smartautoclicker.baseui.menu.MENU_SCALE_MAX
import com.buzbuz.smartautoclicker.baseui.menu.MENU_SCALE_MIN
import com.buzbuz.smartautoclicker.baseui.menu.MENU_SCALE_STEP
import com.buzbuz.smartautoclicker.baseui.menu.isMenuCompact
import com.buzbuz.smartautoclicker.baseui.menu.menuScale
import com.buzbuz.smartautoclicker.baseui.menu.setMenuCompact
import com.buzbuz.smartautoclicker.baseui.menu.setMenuScale
import com.buzbuz.smartautoclicker.overlays.utils.hideSecret
import com.buzbuz.smartautoclicker.domain.Scenario
import com.buzbuz.smartautoclicker.domain.LatencySettings
import com.buzbuz.smartautoclicker.domain.RngSettings
import com.buzbuz.smartautoclicker.domain.RngShape
import com.buzbuz.smartautoclicker.overlays.rng.GLOBAL_RNG_SHAPES
import com.buzbuz.smartautoclicker.overlays.rng.RngAreaEditor
import com.buzbuz.smartautoclicker.overlays.rng.bindLatencyRange
import com.buzbuz.smartautoclicker.overlays.rng.readLatencyRange
import com.buzbuz.smartautoclicker.overlays.rng.title
import com.buzbuz.smartautoclicker.engine.Bridge
import com.buzbuz.smartautoclicker.engine.DEFAULT_BRIDGE_HOST
import com.buzbuz.smartautoclicker.engine.DEFAULT_BRIDGE_PORT
import com.buzbuz.smartautoclicker.engine.bridge
import com.buzbuz.smartautoclicker.engine.latencySettings
import com.buzbuz.smartautoclicker.engine.rngSettings
import com.buzbuz.smartautoclicker.engine.setLatencySettings
import com.buzbuz.smartautoclicker.engine.setRngSettings
import com.buzbuz.smartautoclicker.engine.isAdbEnabled
import com.buzbuz.smartautoclicker.engine.setAdbEnabled
import com.buzbuz.smartautoclicker.engine.setBridge
import com.buzbuz.smartautoclicker.databinding.DialogEditBinding
import com.buzbuz.smartautoclicker.databinding.DialogSettingsBinding
import com.buzbuz.smartautoclicker.databinding.FragmentScenariosBinding
import com.buzbuz.smartautoclicker.databinding.MergeLoadableListBinding

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Fragment displaying the list of click scenario and the creation dialog.
 * If the list is empty, it will hide the list and displays the empty list view.
 */
class ScenarioListFragment : Fragment(), PermissionsDialogFragment.PermissionDialogListener {

    /** ViewModel providing the click scenarios data to the UI. */
    private val scenarioViewModel: ScenarioViewModel by activityViewModels()

    /** ViewBinding containing the views for this fragment. */
    private lateinit var viewBinding: FragmentScenariosBinding
    /** ViewBinding containing the views for the loadable list merge layout. */
    private lateinit var listBinding: MergeLoadableListBinding
    /** Adapter displaying the click scenarios as a list. */
    private lateinit var scenariosAdapter: ScenarioAdapter
    /** The action menu for this fragment. */
    private lateinit var menu: Menu
    /** The last state of the menu, applied again when the creator mode changes. */
    private var lastMenuState: MenuUiState? = null
    /** The result launcher for the projection permission dialog. */
    private lateinit var projectionActivityResult: ActivityResultLauncher<Intent>

    /** The current dialog being displayed. Null if not displayed. */
    private var dialog: AlertDialog? = null
    /** Scenario clicked by the user. */
    private var requestedScenario: Scenario? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        viewBinding = FragmentScenariosBinding.inflate(inflater, container, false)
        listBinding = MergeLoadableListBinding.bind(viewBinding.root)
        return viewBinding.root
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)

        scenariosAdapter = ScenarioAdapter(
            startScenarioListener = ::onStartClicked,
            editClickListener = ::onRenameClicked,
            exportClickListener = ::onExportClicked,
        )

        projectionActivityResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != AppCompatActivity.RESULT_OK) {
                Toast.makeText(requireContext(), R.string.toast_denied_screen_sharing_permission, Toast.LENGTH_SHORT).show()
            } else {
                requestedScenario?.let { scenario ->
                    scenarioViewModel.loadScenario(result.resultCode, result.data!!, scenario)
                    activity?.finishAndRemoveTask()
                }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        this.menu = menu
        inflater.inflate(R.menu.menu_scenario_fragment, menu)

        (menu.findItem(R.id.action_search).actionView as SearchView).apply {
            setIconifiedByDefault(true)
            setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?) = false
                override fun onQueryTextChange(newText: String?): Boolean {
                    scenarioViewModel.updateSearchQuery(newText)
                    return true
                }
            })
            addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
                override fun onViewDetachedFromWindow(arg0: View?) {
                    scenarioViewModel.updateSearchQuery(null)
                    scenarioViewModel.setMenuState(MenuState.SELECTION)
                }

                override fun onViewAttachedToWindow(arg0: View?) {}
            })
        }

        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                scenarioViewModel.menuUiState.collect { menuState ->
                    updateMenu(menuState)
                }
            }
        }

        val toolbar = requireActivity().findViewById<Toolbar>(R.id.toolbar)
        val newsTitle = menu.findItem(R.id.action_news).title.toString()
        val libraryIcon = menu.findItem(R.id.action_library).icon
        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                RemoteStatus.release.combine(RemoteStatus.libraryChanged) { release, changed -> (release != null) to changed }
                    .collect { (newVersion, libraryChanged) ->
                        toolbar?.overflowIcon = toolbar?.overflowIcon?.withBadge(newVersion)
                        menu.findItem(R.id.action_news).title = if (newVersion) newsBadgeTitle(newsTitle) else newsTitle
                        menu.findItem(R.id.action_library).icon = libraryIcon?.withBadge(libraryChanged)
                    }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        listBinding.list.apply {
            addItemDecoration(DividerItemDecoration(context, DividerItemDecoration.VERTICAL))
            adapter = scenariosAdapter
        }

        listBinding.empty.setText(R.string.no_scenarios)
        viewBinding.add.setOnClickListener { onCreateClicked() }

        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                scenarioViewModel.scenarioList.collect {
                    onNewScenarioList(it)
                }
            }
        }

        if (savedInstanceState == null) showNewsOnUpdate()
    }

    /** Opens the tutorial after the first install and the news after an update, then checks the library repository. */
    private fun showNewsOnUpdate() {
        val context = requireContext()
        if (context.consumeNewVersion()) {
            when {
                context.isFreshInstall() -> (activity as? AppCompatActivity)?.let(Tutorial::start)
                context.areNotificationsEnabled() -> showNews()
            }
        }
        checkRemote()
    }

    private fun checkRemote() {
        val context = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            RemoteStatus.check(context)
            RemoteStatus.release.value?.let { if (context.consumeReleaseNotice(it)) showNews() }
        }
    }

    private fun showNews() {
        val manager = activity?.supportFragmentManager ?: return
        if (manager.findFragmentByTag(FRAGMENT_TAG_NEWS_DIALOG) == null) {
            NewsDialogFragment().show(manager, FRAGMENT_TAG_NEWS_DIALOG)
        }
    }

    override fun onPermissionsGranted() {
        showMediaProjectionWarning()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_export ->
                if (scenarioViewModel.menuState.value == MenuState.EXPORT) {
                    showBackupDialog(false, scenarioViewModel.getScenariosSelectedForBackup())
                } else {
                    scenarioViewModel.setMenuState(MenuState.EXPORT)
                }
            R.id.action_import -> showBackupDialog(true)
            R.id.action_news -> showNews()
            R.id.action_library -> activity?.let {
                LibraryDialogFragment().show(it.supportFragmentManager, FRAGMENT_TAG_LIBRARY_DIALOG)
            }
            R.id.action_cancel -> scenarioViewModel.setMenuState(MenuState.SELECTION)
            R.id.action_search -> scenarioViewModel.setMenuState(MenuState.SEARCH)
            R.id.action_select_all -> scenarioViewModel.toggleAllScenarioSelectionForBackup()
            R.id.action_settings -> showSettingsDialog()
            R.id.action_creator -> CreatorDialogFragment()
                .show(childFragmentManager, CreatorDialogFragment.FRAGMENT_TAG_CREATOR_DIALOG)
            R.id.action_delete ->
                if (scenarioViewModel.menuState.value == MenuState.DELETE) {
                    onDeleteSelectedClicked()
                } else {
                    scenarioViewModel.setMenuState(MenuState.DELETE)
                }
            else -> return super.onOptionsItemSelected(item)
        }

        return true
    }

    /**
     * Update the display of the action menu.
     * @param menuState the new ui state for the menu.
     */
    private fun updateMenu(menuState: MenuUiState) {
        lastMenuState = menuState
        menu.apply {
            findItem(R.id.action_creator).isVisible =
                menuState.importBackupVisibility && requireContext().activeCreator() != null
            findItem(R.id.action_search).isVisible = menuState.searchVisibility
            findItem(R.id.action_import).isVisible = menuState.importBackupVisibility
            findItem(R.id.action_news).isVisible = menuState.importBackupVisibility
            findItem(R.id.action_library).isVisible = menuState.importBackupVisibility
            findItem(R.id.action_settings).isVisible = menuState.importBackupVisibility
            findItem(R.id.action_cancel).isVisible = menuState.cancelVisibility
            findItem(R.id.action_select_all).isVisible = menuState.selectAllVisibility
            findItem(R.id.action_export).apply {
                isVisible = menuState.createBackupVisibility
                isEnabled = menuState.createBackupEnabled
                setShowAsAction(showAsAction(menuState.state == MenuState.EXPORT))
                icon = icon?.mutate()?.apply {
                    alpha = menuState.createBackupAlpha
                }
            }
            findItem(R.id.action_delete).apply {
                isVisible = menuState.deleteVisibility
                isEnabled = menuState.deleteEnabled
                setShowAsAction(showAsAction(menuState.state == MenuState.DELETE))
                icon = icon?.mutate()?.apply {
                    alpha = if (menuState.deleteEnabled) 255 else 127
                }
            }
        }
    }

    /**
     * Show an AlertDialog from this fragment.
     * This method will ensure that only one dialog is shown at the same time.
     *
     * @param newDialog the new dialog to be shown.
     */
    private fun showDialog(newDialog: AlertDialog) {
        dialog.let {
            Log.w(TAG, "Requesting show dialog while another one is one screen.")
            it?.dismiss()
        }

        dialog = newDialog
        newDialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        newDialog.setOnDismissListener { dialog = null }
        newDialog.show()
    }

    /**
     * Called when the user clicks on a scenario.
     * @param scenario the scenario clicked.
     */
    private fun onStartClicked(scenario: Scenario) {
        requestedScenario = scenario

        if (!scenarioViewModel.arePermissionsGranted()) {
            activity?.let {
                PermissionsDialogFragment.newInstance().show(it.supportFragmentManager, FRAGMENT_TAG_PERMISSION_DIALOG)
            }
            return
        }

        showMediaProjectionWarning()
    }

    /** Show the media projection start warning. */
    private fun showScreenDialog(scenario: Scenario) {
        val current = SCENARIO_SCREENS.indexOfFirst { (width, height) ->
            minOf(scenario.screenWidth, scenario.screenHeight) == width &&
                    maxOf(scenario.screenWidth, scenario.screenHeight) == height
        }
        showDialog(AlertDialog.Builder(requireContext())
            .setCustomTitle(R.layout.view_dialog_title, R.string.dialog_scenario_screen_title)
            .setSingleChoiceItems(SCENARIO_SCREENS.map { (width, height) -> "${width}x$height" }.toTypedArray(), current) {
                dialog, index ->
                val (width, height) = SCENARIO_SCREENS[index]
                scenarioViewModel.setScenarioScreen(scenario, width, height)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create())
    }

    private fun showSettingsDialog() {
        val context = requireContext()
        val binding = DialogSettingsBinding.inflate(LayoutInflater.from(context))
        val bridge = context.bridge()
        binding.checkAdbEnabled.setOnCheckedChangeListener { _, checked ->
            binding.layoutBridge.visibility = if (checked) View.VISIBLE else View.GONE
        }
        binding.checkAdbEnabled.isChecked = context.isAdbEnabled()
        binding.layoutBridge.visibility = if (binding.checkAdbEnabled.isChecked) View.VISIBLE else View.GONE
        binding.editBridgeHost.setText(bridge.host)
        binding.editBridgePort.setText(bridge.port.toString())
        binding.editBridgeToken.setText(bridge.token)
        binding.editBridgeToken.hideSecret(binding.btnBridgeTokenEye)
        binding.groupMenuMode.check(if (context.isMenuCompact()) R.id.radio_menu_compact else R.id.radio_menu_base)
        binding.seekbarMenuScale.apply {
            max = (MENU_SCALE_MAX - MENU_SCALE_MIN) / MENU_SCALE_STEP
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    binding.textMenuScale.text =
                        getString(R.string.dialog_settings_menu_scale, MENU_SCALE_MIN + progress * MENU_SCALE_STEP)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
            progress = (context.menuScale() - MENU_SCALE_MIN) / MENU_SCALE_STEP
            binding.textMenuScale.text = getString(R.string.dialog_settings_menu_scale, context.menuScale())
        }
        binding.checkNotifications.isChecked = context.areNotificationsEnabled()
        binding.editCreatorCode.setText(context.creatorCode())
        binding.editCreatorCode.hideSecret(binding.btnCreatorCodeEye)
        binding.textCreator.text = context.creator()?.let { getString(R.string.dialog_settings_creator_valid, it.name) }
            ?: getString(R.string.dialog_settings_creator_none)
        binding.checkCreatorMode.isChecked = context.isCreatorModeOn()
        val rng = context.rngSettings()
        val rngEditor = RngAreaEditor(
            binding = binding.settingsRngArea,
            isSwipe = true,
            shapes = GLOBAL_RNG_SHAPES,
            chooseShape = { current, onChosen -> showRngShapeDialog(current, onChosen) },
        )
        rngEditor.show(rng.area)
        binding.checkRngEnabled.setOnCheckedChangeListener { _, checked ->
            binding.layoutRng.visibility = if (checked) View.VISIBLE else View.GONE
        }
        binding.checkRngEnabled.isChecked = rng.enabled
        binding.layoutRng.visibility = if (rng.enabled) View.VISIBLE else View.GONE
        binding.checkRngOnCondition.isChecked = rng.onCondition
        val latency = context.latencySettings()
        binding.settingsLatencyRange.bindLatencyRange(latency.range)
        binding.checkLatencyEnabled.setOnCheckedChangeListener { _, checked ->
            binding.settingsLatencyRange.root.visibility = if (checked) View.VISIBLE else View.GONE
        }
        binding.checkLatencyEnabled.isChecked = latency.enabled
        binding.settingsLatencyRange.root.visibility = if (latency.enabled) View.VISIBLE else View.GONE
        val dialog = AlertDialog.Builder(context)
            .setCustomTitle(R.layout.view_dialog_title, R.string.dialog_settings_title)
            .setView(binding.root)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val code = binding.editCreatorCode.text.toString()
                if (code.isNotBlank() && parseCreatorCode(code) == null) {
                    binding.editCreatorCode.error = getString(R.string.dialog_settings_creator_invalid)
                    binding.editCreatorCode.requestFocus()
                    return@setOnClickListener
                }
                context.setAdbEnabled(binding.checkAdbEnabled.isChecked)
                context.setBridge(
                    Bridge(
                        host = binding.editBridgeHost.text.toString().trim().ifEmpty { DEFAULT_BRIDGE_HOST },
                        port = binding.editBridgePort.text.toString().toIntOrNull() ?: DEFAULT_BRIDGE_PORT,
                        token = binding.editBridgeToken.text.toString().trim(),
                    )
                )
                context.setMenuCompact(binding.groupMenuMode.checkedRadioButtonId == R.id.radio_menu_compact)
                context.setMenuScale(MENU_SCALE_MIN + binding.seekbarMenuScale.progress * MENU_SCALE_STEP)
                RemoteStatus.setNotificationsEnabled(context, binding.checkNotifications.isChecked)
                context.setCreatorCode(code)
                context.setCreatorModeOn(binding.checkCreatorMode.isChecked)
                context.setLatencySettings(
                    LatencySettings(
                        enabled = binding.checkLatencyEnabled.isChecked,
                        range = binding.settingsLatencyRange.readLatencyRange(latency.range),
                    )
                )
                context.setRngSettings(
                    RngSettings(
                        enabled = binding.checkRngEnabled.isChecked,
                        onCondition = binding.checkRngOnCondition.isChecked,
                        area = rngEditor.area,
                    )
                )
                lastMenuState?.let(::updateMenu)
                if (binding.checkNotifications.isChecked) checkRemote()
                dialog.dismiss()
            }
        }
        showDialog(dialog)
    }

    private fun showRngShapeDialog(current: RngShape, onChosen: (RngShape) -> Unit) {
        AlertDialog.Builder(requireContext())
            .setCustomTitle(R.layout.view_dialog_title, R.string.rng_shape_title)
            .setSingleChoiceItems(
                GLOBAL_RNG_SHAPES.map { getString(it.title()) }.toTypedArray(),
                GLOBAL_RNG_SHAPES.indexOf(current),
            ) { dialog, index ->
                onChosen(GLOBAL_RNG_SHAPES[index])
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showMediaProjectionWarning() {
        getSystemService(requireContext(), MediaProjectionManager::class.java)?.let { projectionManager ->
            projectionActivityResult.launch(projectionManager.createScreenCaptureIntent())
        }
    }

    /**
     * Called when the user clicks on the export button of a scenario.
     *
     * @param scenario the scenario clicked.
     */
    private fun onExportClicked(scenario: Scenario) {
        scenarioViewModel.toggleScenarioSelectionForBackup(scenario.id)
    }

    /**
     * Called when a creator clicks on the post button of a scenario.
     * @param scenario the scenario to post to the library.
     */
    private fun onPostClicked(scenario: Scenario) {
        PostDialogFragment.newInstance(scenario).show(childFragmentManager, PostDialogFragment.FRAGMENT_TAG_POST_DIALOG)
    }

    /**
     * Called when the user clicks on the add scenario button.
     * Create and show the [dialog]. Upon Ok press, creates the scenario.
     */
    private fun onCreateClicked() {
        val dialogViewBinding = DialogEditBinding.inflate(LayoutInflater.from(context))
        showDialog(AlertDialog.Builder(requireContext())
            .setCustomTitle(R.layout.view_dialog_title, R.string.dialog_add_scenario_title)
            .setView(dialogViewBinding.root)
            .setPositiveButton(android.R.string.ok) { _: DialogInterface, _: Int ->
                scenarioViewModel.createScenario(requireContext(), dialogViewBinding.editName.text.toString())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create())
    }

    /**
     * Called when the user clicks on the delete button of a scenario.
     * Create and show the [dialog]. Upon Ok press, delete the scenario.
     *
     * @param scenario the scenario to delete.
     */
    private fun onDeleteSelectedClicked() {
        val count = scenarioViewModel.getScenariosSelectedForBackup().size
        showDialog(AlertDialog.Builder(requireContext())
            .setCustomTitle(R.layout.view_dialog_title, R.string.dialog_delete_scenario_title)
            .setMessage(resources.getQuantityString(R.plurals.dialog_delete_selected_message, count, count))
            .setPositiveButton(android.R.string.ok) { _: DialogInterface, _: Int ->
                scenarioViewModel.deleteSelectedScenarios()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create())
    }

    private fun onDeleteClicked(scenario: Scenario) {
        showDialog(AlertDialog.Builder(requireContext())
            .setCustomTitle(R.layout.view_dialog_title, R.string.dialog_delete_scenario_title)
            .setMessage(resources.getString(R.string.dialog_delete_scenario_message, scenario.name))
            .setPositiveButton(android.R.string.ok) { _: DialogInterface, _: Int ->
                scenarioViewModel.deleteScenario(scenario)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create())
    }

    /**
     * Called when the user clicks on the rename button of a scenario.
     * Create and show the [dialog]. Upon Ok press, rename the scenario.
     *
     * @param scenario the scenario to rename.
     */
    private fun onRenameClicked(scenario: Scenario) {
        val dialogViewBinding = DialogEditBinding.inflate(LayoutInflater.from(context))
        val dialog = AlertDialog.Builder(requireContext())
            .setCustomTitle(R.layout.view_dialog_title, R.string.dialog_rename_scenario_title)
            .setView(dialogViewBinding.root)
            .setPositiveButton(android.R.string.ok) { _: DialogInterface, _: Int ->
                scenarioViewModel.renameScenario(scenario, dialogViewBinding.editName.text.toString())
            }
            .setNegativeButton(R.string.dialog_scenario_delete_button) { _: DialogInterface, _: Int ->
                onDeleteClicked(scenario)
            }
            .setNeutralButton(R.string.dialog_scenario_screen_button) { _: DialogInterface, _: Int ->
                showScreenDialog(scenario)
            }
            .create()
        dialog.setOnShowListener {
            dialogViewBinding.editName.apply {
                setText(scenario.name)
                setSelection(0, scenario.name.length)
            }
        }
        dialogViewBinding.btnPost.apply {
            visibility = if (requireContext().activeCreator() != null) View.VISIBLE else View.GONE
            setOnClickListener {
                dialog.dismiss()
                onPostClicked(scenario)
            }
        }
        showDialog(dialog)
    }

    /**
     * Observer upon the list of click scenarios.
     * Will update the list/empty view according to the current click scenarios
     */
    private fun onNewScenarioList(scenarios: List<ScenarioItem>) {
        listBinding.apply {
            loading.visibility = View.GONE
            if (scenarios.isEmpty()) {
                list.visibility = View.GONE
                empty.visibility = View.VISIBLE
            } else {
                list.visibility = View.VISIBLE
                empty.visibility = View.GONE
            }
        }

        scenariosAdapter.submitList(scenarios)
    }

    /**
     * Shows the backup dialog fragment.
     *
     * @param isImport true to display in import mode, false for export.
     * @param scenariosToBackup the list of identifiers for the scenarios to export. Null if isImport = true.
     */
    private fun showBackupDialog(isImport: Boolean, scenariosToBackup: Collection<Long>? = null) {
        activity?.let {
            BackupDialogFragment
                .newInstance(isImport, scenariosToBackup)
                .show(it.supportFragmentManager, FRAGMENT_TAG_BACKUP_DIALOG)
        }
        scenarioViewModel.setMenuState(MenuState.SELECTION)
    }
}

/** Tag for scenario list fragment. */
const val FRAGMENT_TAG_SCENARIO_LIST = "ScenarioList"
/** Tag for logs. */
private const val TAG = "ScenarioListFragment"

private val SCENARIO_SCREENS = listOf(720 to 1280, 900 to 1600, 1080 to 1920)

private fun showAsAction(inToolbar: Boolean): Int =
    if (inToolbar) MenuItem.SHOW_AS_ACTION_ALWAYS else MenuItem.SHOW_AS_ACTION_NEVER

/** @return the title of the news with a red ! after it, telling a new version is out. */
private fun Fragment.newsBadgeTitle(title: String): CharSequence = SpannableString("$title  !").apply {
    setSpan(ForegroundColorSpan(ContextCompat.getColor(requireContext(), R.color.badge)), title.length, length, 0)
    setSpan(StyleSpan(Typeface.BOLD), title.length, length, 0)
}

private fun Drawable.withBadge(badge: Boolean): Drawable = when {
    badge && this !is BadgeDrawable -> BadgeDrawable(this)
    !badge && this is BadgeDrawable -> icon
    else -> this
}
