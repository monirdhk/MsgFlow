/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;

import java.util.Arrays;
import java.util.List;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.CampaignCreateActivity;
import com.monir.msgflow.adapters.CampaignAdapter;
import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.util.ToastUtil;

public class CampaignsFragment extends Fragment {
    private CampaignRepository repository;
    private CampaignAdapter adapter;
    private View layoutEmpty;
    private LiveData<List<CampaignEntity>> currentLive;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_campaigns, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = new CampaignRepository(requireContext());

        layoutEmpty = view.findViewById(R.id.layout_empty);
        view.findViewById(R.id.btn_empty_new_campaign).setOnClickListener(v ->
                CampaignCreateActivity.open(requireContext()));
        RecyclerView rv = view.findViewById(R.id.rv_campaigns);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new CampaignAdapter();
        rv.setAdapter(adapter);
        adapter.setListener(c -> onOpenCampaign(c.campaignId));

        ChipGroup chipGroup = view.findViewById(R.id.chip_group_filter);
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_active) {
                observeFiltered(Arrays.asList(
                        CampaignEntity.STATUS_DRAFT,
                        CampaignEntity.STATUS_READY,
                        CampaignEntity.STATUS_RUNNING,
                        CampaignEntity.STATUS_PAUSED));
            } else if (id == R.id.chip_completed) {
                observeFiltered(List.of(CampaignEntity.STATUS_COMPLETED));
            } else if (id == R.id.chip_failed) {
                observeFiltered(Arrays.asList(CampaignEntity.STATUS_FAILED, CampaignEntity.STATUS_CANCELLED));
            } else {
                observeAll();
            }
        });

        view.findViewById(R.id.fab_new_campaign).setOnClickListener(v ->
                CampaignCreateActivity.open(requireContext()));

        observeAll();
    }

    private void onOpenCampaign(long campaignId) {
        com.monir.msgflow.activities.CampaignDetailActivity.open(requireContext(), campaignId);
    }

    private void observeAll() {
        if (currentLive != null) currentLive.removeObservers(getViewLifecycleOwner());
        currentLive = repository.observeAllCampaigns();
        currentLive.observe(getViewLifecycleOwner(), list -> {
            adapter.setItems(list);
            layoutEmpty.setVisibility(list == null || list.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private void observeFiltered(List<String> statuses) {
        if (currentLive != null) currentLive.removeObservers(getViewLifecycleOwner());
        currentLive = repository.observeByStatuses(statuses);
        currentLive.observe(getViewLifecycleOwner(), list -> {
            adapter.setItems(list);
            layoutEmpty.setVisibility(list == null || list.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }
}
