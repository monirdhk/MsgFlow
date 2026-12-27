/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.ContactDetailActivity;
import com.monir.msgflow.activities.ContactEditActivity;
import com.monir.msgflow.activities.ContactListDetailActivity;
import com.monir.msgflow.adapters.ContactAdapter;
import com.monir.msgflow.adapters.ContactListAdapter;
import com.monir.msgflow.data.ContactRepository;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.model.ContactListWithCount;
import com.monir.msgflow.util.ToastUtil;

public class ContactsFragment extends Fragment {
    public static final String ARG_INITIAL_TAB = "arg_initial_tab";
    public static final int TAB_CONTACTS = 0;
    public static final int TAB_LISTS = 1;

    private ContactRepository repository;
    private ContactAdapter contactAdapter;
    private ContactListAdapter listAdapter;

    private TabLayout tabLayout;
    private TextInputEditText etSearch;
    private RecyclerView rvContacts, rvLists;
    private TextView tvEmpty, tvSelectedCount;
    private View layoutSelectionBar, layoutListsActions;
    private ImageButton btnSort, btnMoreAction;
    private ExtendedFloatingActionButton fabAdd;

    private int activeTab = TAB_CONTACTS;
    private int sortMode = ContactRepository.SORT_NAME_ASC;
    private String currentQuery = "";
    private LiveData<List<ContactEntity>> contactsLive;
    private LiveData<List<ContactListWithCount>> listsLive;
    private int latestContactCount = 0;
    private int latestListCount = 0;

    public static ContactsFragment newInstance(int initialTab) {
        ContactsFragment f = new ContactsFragment();
        Bundle b = new Bundle();
        b.putInt(ARG_INITIAL_TAB, initialTab);
        f.setArguments(b);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_contacts, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = new ContactRepository(requireContext());

        tabLayout = view.findViewById(R.id.tab_layout);
        etSearch = view.findViewById(R.id.et_search);
        rvContacts = view.findViewById(R.id.rv_contacts);
        rvLists = view.findViewById(R.id.rv_lists);
        tvEmpty = view.findViewById(R.id.tv_empty);
        tvSelectedCount = view.findViewById(R.id.tv_selected_count);
        layoutSelectionBar = view.findViewById(R.id.layout_selection_bar);
        layoutListsActions = view.findViewById(R.id.layout_lists_actions);
        btnSort = view.findViewById(R.id.btn_sort);
        btnMoreAction = view.findViewById(R.id.btn_more_action);
        fabAdd = view.findViewById(R.id.fab_add);

        rvContacts.setLayoutManager(new LinearLayoutManager(requireContext()));
        contactAdapter = new ContactAdapter();
        rvContacts.setAdapter(contactAdapter);

        rvLists.setLayoutManager(new LinearLayoutManager(requireContext()));
        listAdapter = new ContactListAdapter();
        rvLists.setAdapter(listAdapter);
        listAdapter.setListener(item -> ContactListDetailActivity.open(requireContext(), item.listId));

        contactAdapter.setListener(new ContactAdapter.Listener() {
            @Override
            public void onContactClick(ContactEntity contact) {
                ContactDetailActivity.open(requireContext(), contact.contactId);
            }

            @Override
            public void onContactLongClick(ContactEntity contact) {
                if (!contactAdapter.isSelectionMode()) {
                    contactAdapter.setSelectionMode(true);
                }
                contactAdapter.toggleSelection(contact.contactId);
            }

            @Override
            public void onSelectionChanged(int selectedCount) {
                if (contactAdapter.isSelectionMode()) {
                    layoutSelectionBar.setVisibility(View.VISIBLE);
                    tvSelectedCount.setText(selectedCount + " selected");
                } else {
                    layoutSelectionBar.setVisibility(View.GONE);
                }
            }
        });

        view.findViewById(R.id.btn_sel_all).setOnClickListener(v -> contactAdapter.selectAll());
        view.findViewById(R.id.btn_sel_close).setOnClickListener(v -> contactAdapter.setSelectionMode(false));
        view.findViewById(R.id.btn_sel_delete).setOnClickListener(v -> confirmBulkDelete());
        view.findViewById(R.id.btn_sel_add_list).setOnClickListener(v -> showBulkAddToListDialog());
        view.findViewById(R.id.btn_sel_campaign).setOnClickListener(v -> onCreateCampaignFromSelected());
        view.findViewById(R.id.btn_merge_lists).setOnClickListener(v -> showMergeListsDialog());

        btnSort.setOnClickListener(v -> showSortDialog());
        btnMoreAction.setOnClickListener(v -> onExportContactsClicked());

        fabAdd.setOnClickListener(v -> {
            if (activeTab == TAB_CONTACTS) {
                ContactEditActivity.open(requireContext(), 0L);
            } else {
                showCreateListDialog();
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s != null ? s.toString().trim() : "";
                if (activeTab == TAB_CONTACTS) observeContacts();
                else observeLists();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                activeTab = tab.getPosition();
                updateTabUi();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        if (getArguments() != null && getArguments().getInt(ARG_INITIAL_TAB, TAB_CONTACTS) == TAB_LISTS) {
            TabLayout.Tab listTab = tabLayout.getTabAt(TAB_LISTS);
            if (listTab != null) listTab.select();
        }

        observeContacts();
        observeLists();
        updateTabUi();
    }

    protected void onCreateCampaignFromSelected() {
        List<Long> ids = contactAdapter.getSelectedIds();
        if (ids.isEmpty()) {
            ToastUtil.show(requireContext(), R.string.no_recipients_selected);
            return;
        }
        long[] arr = new long[ids.size()];
        for (int i = 0; i < ids.size(); i++) arr[i] = ids.get(i);
        contactAdapter.setSelectionMode(false);
        com.monir.msgflow.activities.CampaignCreateActivity.openForContacts(requireContext(), arr);
    }

    private boolean pendingExportXlsx = true;
    private androidx.activity.result.ActivityResultLauncher<android.content.Intent> exportLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        exportLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == android.app.Activity.RESULT_OK && result.getData() != null) {
                        android.net.Uri uri = result.getData().getData();
                        if (uri != null) exportContactsToUri(uri);
                    }
                });
    }

    protected void onExportContactsClicked() {
        String[] options = {"Excel (.xlsx)", "CSV (UTF-8)"};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.export_contacts)
                .setItems(options, (d, which) -> {
                    pendingExportXlsx = (which == 0);
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                    i.setType(pendingExportXlsx
                            ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            : "text/csv");
                    i.putExtra(android.content.Intent.EXTRA_TITLE,
                            pendingExportXlsx ? "msgflow_contacts.xlsx" : "msgflow_contacts.csv");
                    exportLauncher.launch(i);
                })
                .show();
    }

    private void exportContactsToUri(android.net.Uri uri) {
        repository.getAllContactsSync(contacts -> {
            if (contacts == null || contacts.isEmpty()) {
                ToastUtil.show(requireContext(), "No contacts to export.");
                return;
            }
            com.monir.msgflow.util.AppExecutors.getInstance().diskIO().execute(() -> {
                try (java.io.OutputStream out = requireContext().getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IllegalStateException("Cannot open export file");
                    if (pendingExportXlsx) {
                        com.monir.msgflow.util.SpreadsheetExporter.exportContactsToXlsx(contacts, out);
                    } else {
                        com.monir.msgflow.util.SpreadsheetExporter.exportContactsToCsv(contacts, out);
                    }
                    com.monir.msgflow.util.AppExecutors.getInstance().mainThread().execute(() ->
                            ToastUtil.show(requireContext(), "Exported " + contacts.size() + " contact(s)."));
                } catch (Exception e) {
                    com.monir.msgflow.util.AppExecutors.getInstance().mainThread().execute(() ->
                            ToastUtil.show(requireContext(), "Export failed: " + e.getMessage()));
                }
            });
        });
    }

    private void updateTabUi() {
        boolean isContacts = (activeTab == TAB_CONTACTS);
        rvContacts.setVisibility(isContacts ? View.VISIBLE : View.GONE);
        rvLists.setVisibility(isContacts ? View.GONE : View.VISIBLE);
        layoutListsActions.setVisibility(isContacts ? View.GONE : View.VISIBLE);
        btnSort.setVisibility(isContacts ? View.VISIBLE : View.GONE);
        btnMoreAction.setVisibility(isContacts ? View.VISIBLE : View.GONE);
        if (!isContacts) contactAdapter.setSelectionMode(false);
        fabAdd.setText(isContacts ? R.string.add_contact : R.string.create_list);
        fabAdd.setIconResource(isContacts ? R.drawable.ic_person_add : R.drawable.ic_list_add);
        etSearch.setHint(isContacts ? R.string.search_contacts_hint : R.string.search_lists_hint);
        updateEmptyState();
    }

    private void observeContacts() {
        if (contactsLive != null) contactsLive.removeObservers(getViewLifecycleOwner());
        contactsLive = repository.searchAndSortContacts(currentQuery, sortMode);
        contactsLive.observe(getViewLifecycleOwner(), list -> {
            latestContactCount = list != null ? list.size() : 0;
            contactAdapter.setItems(list);
            updateEmptyState();
        });
    }

    private void observeLists() {
        if (listsLive != null) listsLive.removeObservers(getViewLifecycleOwner());
        listsLive = repository.observeListsWithCount(currentQuery);
        listsLive.observe(getViewLifecycleOwner(), list -> {
            latestListCount = list != null ? list.size() : 0;
            listAdapter.setItems(list);
            updateEmptyState();
        });
    }

    private void updateEmptyState() {
        if (activeTab == TAB_CONTACTS) {
            tvEmpty.setText(R.string.empty_contacts);
            tvEmpty.setVisibility(latestContactCount == 0 ? View.VISIBLE : View.GONE);
        } else {
            tvEmpty.setText(R.string.empty_lists);
            tvEmpty.setVisibility(latestListCount == 0 ? View.VISIBLE : View.GONE);
        }
    }

    private void showSortDialog() {
        String[] options = {"Name (A–Z)", "Name (Z–A)", "Recently Updated"};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.sort)
                .setSingleChoiceItems(options, sortMode, (d, which) -> {
                    sortMode = which;
                    observeContacts();
                    d.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showCreateListDialog() {
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(requireContext());
        etName.setHint(R.string.list_name);
        container.addView(etName);

        EditText etDesc = new EditText(requireContext());
        etDesc.setHint(R.string.list_description);
        container.addView(etDesc);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.create_list)
                .setView(container)
                .setPositiveButton(R.string.create, (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) {
                        ToastUtil.show(requireContext(), "List name is required.");
                        return;
                    }
                    repository.createList(name, etDesc.getText().toString(),
                            id -> ToastUtil.show(requireContext(), "Created list \"" + name + "\"."));
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showMergeListsDialog() {
        List<ContactListWithCount> lists = listAdapter.getItems();
        if (lists.size() < 2) {
            ToastUtil.show(requireContext(), "Create at least 2 lists to merge.");
            return;
        }
        String[] labels = new String[lists.size()];
        boolean[] checked = new boolean[lists.size()];
        for (int i = 0; i < lists.size(); i++) {
            ContactListWithCount item = lists.get(i);
            labels[i] = item.listName + " (" + item.memberCount + ")";
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.merge_lists)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Next", (d, w) -> {
                    List<Long> sourceIds = new ArrayList<>();
                    for (int i = 0; i < lists.size(); i++) {
                        if (checked[i]) sourceIds.add(lists.get(i).listId);
                    }
                    if (sourceIds.size() < 2) {
                        ToastUtil.show(requireContext(), "Select at least 2 lists to merge.");
                        return;
                    }
                    showMergeTargetDialog(sourceIds);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showMergeTargetDialog(List<Long> sourceIds) {
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(requireContext());
        etName.setHint("New merged list name");
        container.addView(etName);

        EditText etDesc = new EditText(requireContext());
        etDesc.setHint(R.string.list_description);
        container.addView(etDesc);

        CheckBox cbDeleteSources = new CheckBox(requireContext());
        cbDeleteSources.setText("Delete source lists after merging (contacts preserved)");
        container.addView(cbDeleteSources);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Merged List Details")
                .setView(container)
                .setPositiveButton(R.string.merge, (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) {
                        ToastUtil.show(requireContext(), "Merged list name is required.");
                        return;
                    }
                    repository.mergeLists(sourceIds, 0L, name, etDesc.getText().toString(),
                            cbDeleteSources.isChecked(),
                            targetId -> ToastUtil.show(requireContext(), "Merged into \"" + name + "\"."));
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmBulkDelete() {
        List<Long> ids = contactAdapter.getSelectedIds();
        if (ids.isEmpty()) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.delete)
                .setMessage("Delete " + ids.size() + " selected contact(s)? They will also be removed from all lists.")
                .setPositiveButton(R.string.delete, (d, w) ->
                        repository.deleteContactsByIds(ids, () -> {
                            contactAdapter.setSelectionMode(false);
                            ToastUtil.show(requireContext(), "Deleted " + ids.size() + " contact(s).");
                        }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showBulkAddToListDialog() {
        List<Long> contactIds = contactAdapter.getSelectedIds();
        if (contactIds.isEmpty()) return;
        repository.getAllListsSync(lists -> {
            if (lists == null || lists.isEmpty()) {
                ToastUtil.show(requireContext(), "Create a contact list first.");
                return;
            }
            String[] names = new String[lists.size()];
            boolean[] checked = new boolean[lists.size()];
            for (int i = 0; i < lists.size(); i++) names[i] = lists.get(i).listName;
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.add_to_list)
                    .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                    .setPositiveButton(R.string.add, (dialog, which) -> {
                        List<Long> listIds = new ArrayList<>();
                        for (int i = 0; i < lists.size(); i++) {
                            if (checked[i]) listIds.add(lists.get(i).listId);
                        }
                        if (!listIds.isEmpty()) {
                            repository.addContactsToLists(contactIds, listIds, () -> {
                                contactAdapter.setSelectionMode(false);
                                ToastUtil.show(requireContext(), "Added contacts to selected list(s).");
                            });
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }
}
