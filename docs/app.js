/*
 * Copyright (C) 2026 Monir Hossain / MsgFlow contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

(function () {
  "use strict";

  const RELEASES_API = "https://api.github.com/repos/monirdhk/MsgFlow/releases/latest";
  const RELEASES_FALLBACK = "https://github.com/monirdhk/MsgFlow/releases/latest";
  const STORAGE_LANG = "msgflow_site_lang";
  const STORAGE_THEME = "msgflow_site_theme";

  const TRANSLATIONS = {
    en: {
      skip_to_content: "Skip to content",
      nav_features: "Features",
      nav_workflow: "How It Works",
      nav_privacy: "Privacy",
      nav_install: "Install",
      nav_faq: "FAQ",
      header_download: "Download APK",
      lang_toggle: "বাংলা",
      theme_toggle_label: "Toggle color theme",
      menu_toggle_label: "Toggle navigation menu",

      hero_kicker: "Open-Source Android App · GPL-3.0",
      hero_title: "Import. Organize. Send — completely offline.",
      hero_desc:
        "MsgFlow is a standalone Smart SMS and Contact Management Android app that sends personalized messages directly from your device's SIM card, one by one — with zero INTERNET permission, no cloud relays, and full English & বাংলা support.",
      hero_cta_download: "Download Latest APK",
      hero_cta_github: "View Source on GitHub",
      hero_fact_android: "Android 8.0+ (API 26–35)",
      hero_fact_offline: "Zero INTERNET permission",
      hero_fact_bilingual: "English & বাংলা UI",
      hero_fact_license: "Free & open-source (GPL-3.0)",

      tab_compose: "Compose",
      tab_sending: "Sending",
      tab_import: "Import",
      mock_offline_badge: "OFFLINE",
      mock_template_label: "Message template",
      mock_preview_label: "Live preview · Rahim",
      mock_preview_body: "আসসালামু আলাইকুম Rahim, আপনার বকেয়া ৳500 নিশ্চিত করা হয়েছে।",
      mock_sim_chip: "SIM 1 · GP",
      mock_seg_chip: "1 UCS-2 SMS",
      mock_queue_label: "Sequential queue",
      mock_queue_status: "Running (34 / 50)",
      mock_status_delivered: "DELIVERED",
      mock_status_sent: "SENT",
      mock_status_pending: "PENDING",
      mock_queue_note: "Locked to SIM 1. Auto-pauses if SIM is removed or batch limit is reached.",
      mock_import_label: "contacts_sample.csv · 3 rows mapped",
      mock_import_zero_chip: "017… preserved",
      mock_import_note: "Preview and edit before queueing. MsgFlow never auto-sends after import.",

      features_kicker: "Capabilities",
      features_title: "Built for reliable, offline SMS campaigns",
      features_sub:
        "Everything runs locally on your phone inside a Room SQLite database — fast, predictable, and transparent.",
      feat_1_title: "Excel, ODS & CSV Import",
      feat_1_desc:
        "Import .xls, .xlsx, .ods, and .csv files up to 5,000 rows (50 MB) with Bangla UTF-8 support, automatic column mapping, scientific-notation guards, and inline preview editing.",
      feat_2_title: "Contacts & Custom Lists",
      feat_2_desc:
        "Store phone numbers safely as strings to preserve leading zeros (013–019). Add single contacts via Android's ACTION_PICK picker with zero READ_CONTACTS permission, organize unlimited lists, merge without duplicates, and export CSV/XLSX.",
      feat_3_title: "5-Source Campaigns & Templates",
      feat_3_desc:
        "Launch from All Contacts, Contact Lists, Selected Contacts, Paste Numbers (comma, newline, or Bangla digits), or Spreadsheet Import. Reuse saved templates, estimate GSM-7 / UCS-2 segments and SMS cost with customizable currency (৳, $, €, SAR, or custom symbol), and schedule offline reminders.",
      feat_4_title: "Single-SIM Sequential Sending",
      feat_4_desc:
        "Sends strictly one SMS at a time with configurable delay, randomization, and auto-pause batch limits (max 500 SMS per session; resume anytime for larger lists). Locks to one SIM, tracks SMS_SENT separately from SMS_DELIVERED, and never silently switches SIMs.",
      feat_5_title: "Safe Recovery & Selective Retry",
      feat_5_desc:
        "Runs inside a dataSync foreground service with Pause/Resume notification actions. After a reboot or interruption, SENDING entries become UNKNOWN and campaigns pause safely — never auto-resending duplicates. Retry FAILED rows only.",
      feat_6_title: "Reports, Logs & Offline Backup",
      feat_6_desc:
        "Switch between English and বাংলা instantly, filter live queue + history (Sent, Failed, Pending, Unknown), export CSV or multi-sheet XLSX reports, share phone-redacted debug logs, and back up/restore the WAL-checkpointed SQLite database.",

      workflow_kicker: "How It Works",
      workflow_title: "Four clear steps from list to sent",
      workflow_sub:
        "Every campaign requires explicit preview and confirmation so nothing ever sends by accident.",
      step_1_title: "Import or Select",
      step_1_desc:
        "Load a spreadsheet, paste mixed numbers, pick from Contacts, or select a custom list.",
      step_2_title: "Compose & Preview",
      step_2_desc:
        "Write one template with {name} variables or use individual messages per row with live segment and cost preview.",
      step_3_title: "Lock SIM & Confirm",
      step_3_desc:
        "Choose a specific SIM slot, check skipped duplicates or invalid numbers, and tap Start Campaign.",
      step_4_title: "Track & Export",
      step_4_desc:
        "Monitor live progress from the notification or detail screen, retry only failed rows, and export CSV/XLSX reports.",

      privacy_kicker: "Privacy & Permissions",
      privacy_title: "Zero INTERNET permission. Your contacts never leave your device.",
      privacy_sub:
        "Every release build is verified in CI to confirm android.permission.INTERNET is completely absent from the merged Android manifest.",
      perm_col_name: "Permission",
      perm_col_purpose: "Why it is needed",
      perm_col_when: "Requested",
      perm_send_sms: "Submit queued SMS messages directly through Android's SmsManager.",
      perm_phone_state: "Detect active SIM subscriptions so sending stays locked to your chosen SIM.",
      perm_notifications: "Show sending progress, Pause/Resume controls, and scheduled reminder alerts.",
      perm_fgs: "Keep a user-initiated campaign running safely when switching apps.",
      perm_boot: "Pause interrupted campaigns after reboot and reschedule reminder alarms (never auto-sends).",
      perm_when_send: "Runtime (at send)",
      perm_when_sim: "Runtime (at SIM pick)",
      perm_when_notif: "Runtime (API 33+)",
      perm_when_install: "Install-time",
      never_title: "Permissions never requested",
      never_sub:
        "No analytics, no ads, no cloud sync, and no external storage dumps — imports and backups use Android's Storage Access Framework.",

      install_kicker: "Download & Specs",
      install_title: "Install on Android 8.0 or newer",
      install_sub:
        "Download the universal signed APK directly from GitHub Releases and verify its checksum anytime.",
      install_box_title: "Latest Release",
      release_label_version: "Version",
      release_label_published: "Published",
      release_label_size: "APK Size",
      release_size_fallback: "Universal APK",
      install_step_1: "Download the MsgFlow universal .apk from the button below.",
      install_step_2: "Open the downloaded file on your Android device and allow installation from unknown apps if prompted.",
      install_step_3: "Grant SMS, Phone, and Notification permissions only when you start sending a campaign.",
      install_btn_apk: "Download Universal APK",
      install_btn_releases: "All Releases & SHA-256",
      sample_contacts: "contacts_sample.csv",
      sample_campaign: "campaign_sample.csv",
      install_note:
        "Signing note: Releases built with an ephemeral CI key may require backing up your database (Settings → Backup Database) and uninstalling the older APK before installing a newer build signed with a different key.",

      specs_title: "Technical Specifications",
      spec_package: "Package ID",
      spec_version: "Target / Min SDK",
      spec_stack: "Language & UI",
      spec_db: "Local Database",
      spec_excel: "Spreadsheet Engine",
      spec_langs: "Localization",
      spec_license: "License",

      faq_kicker: "FAQ",
      faq_title: "Common questions",
      faq_1_q: "Does MsgFlow upload my contacts or SMS messages anywhere?",
      faq_1_a:
        "No. MsgFlow does not even declare android.permission.INTERNET. All contacts, templates, queues, history, and backups stay strictly on your device.",
      faq_2_q: "Why might Google Play Protect show a warning on a sideloaded APK?",
      faq_2_a:
        "Apps distributed outside the Play Store that request SEND_SMS and READ_PHONE_STATE — especially when signed with a temporary CI key — can trigger automated Play Protect warnings even when completely offline and open source. You can inspect the full source code and CI logs on GitHub and verify the release SHA-256 checksum.",
      faq_3_q: "How does MsgFlow keep Bangladeshi mobile numbers like 017… from losing the leading zero?",
      faq_3_a:
        "All phone numbers are stored as text strings in Room SQLite, not numbers. During spreadsheet import, Apache POI uses NumberToTextConverter to avoid scientific notation and restores missing leading zeros for standard 10-digit Bangladeshi numbers.",
      faq_4_q: "What happens if my phone restarts or my SIM card is removed mid-campaign?",
      faq_4_a:
        "If the locked SIM disappears, MsgFlow immediately pauses instead of switching to the other SIM. After a reboot or app crash, any in-flight SENDING row is marked UNKNOWN and the campaign stays PAUSED so duplicate messages are never auto-resent.",
      faq_5_q: "How do I back up my data or update safely?",
      faq_5_a:
        "Open Settings → Backup Database to export a WAL-checkpointed SQLite backup file via Android's file picker. After installing an update, restore it anytime from Settings → Restore Database.",

      footer_tagline:
        "Offline-first Smart SMS & Contact Management for Android. Zero internet, full control, open source.",
      footer_col_project: "Project",
      footer_col_docs: "Documentation",
      footer_link_repo: "GitHub Repository",
      footer_link_releases: "Releases",
      footer_link_changelog: "Changelog",
      footer_link_issues: "Report an Issue",
      footer_link_arch: "Architecture",
      footer_link_schema: "Database Schema",
      footer_link_security: "Security Policy",
      footer_link_license: "GPL-3.0 License",
      footer_copy: "© 2026 Monir Hossain / MsgFlow contributors.",
      footer_gpl: "Licensed under GNU GPL v3.0 or later."
    },
    bn: {
      skip_to_content: "মূল অংশে যান",
      nav_features: "ফিচারসমূহ",
      nav_workflow: "কীভাবে কাজ করে",
      nav_privacy: "প্রাইভেসি",
      nav_install: "ইনস্টল",
      nav_faq: "প্রশ্নোত্তর",
      header_download: "APK ডাউনলোড",
      lang_toggle: "English",
      theme_toggle_label: "লাইট বা ডার্ক থিম পরিবর্তন করুন",
      menu_toggle_label: "নেভিগেশন মেনু খুলুন বা বন্ধ করুন",

      hero_kicker: "ওপেন-সোর্স অ্যান্ড্রয়েড অ্যাপ · GPL-3.0",
      hero_title: "ইম্পোর্ট। সাজানো। পাঠানো — সম্পূর্ণ অফলাইনে।",
      hero_desc:
        "MsgFlow একটি স্বতন্ত্র স্মার্ট SMS ও কনট্যাক্ট ম্যানেজমেন্ট অ্যান্ড্রয়েড অ্যাপ, যা আপনার ফোনের সিম কার্ড থেকেই একটি একটি করে ব্যক্তিগতকৃত মেসেজ পাঠায় — কোনো INTERNET পারমিশন নেই, কোনো ক্লাউড সার্ভার নেই, আর পূর্ণ ইংরেজি ও বাংলা সাপোর্ট আছে।",
      hero_cta_download: "সর্বশেষ APK ডাউনলোড করুন",
      hero_cta_github: "GitHub-এ সোর্স কোড দেখুন",
      hero_fact_android: "Android 8.0+ (API 26–35)",
      hero_fact_offline: "শূন্য INTERNET পারমিশন",
      hero_fact_bilingual: "English ও বাংলা ইন্টারফেস",
      hero_fact_license: "ফ্রি ও ওপেন-সোর্স (GPL-3.0)",

      tab_compose: "রচনা",
      tab_sending: "পাঠানো হচ্ছে",
      tab_import: "ইম্পোর্ট",
      mock_offline_badge: "অফলাইন",
      mock_template_label: "মেসেজ টেমপ্লেট",
      mock_preview_label: "লাইভ প্রিভিউ · রহিম",
      mock_preview_body: "আসসালামু আলাইকুম Rahim, আপনার বকেয়া ৳500 নিশ্চিত করা হয়েছে।",
      mock_sim_chip: "সিম ১ · GP",
      mock_seg_chip: "১টি UCS-2 SMS",
      mock_queue_label: "ক্রমবদ্ধ কিউ",
      mock_queue_status: "চলছে (৩৪ / ৫০)",
      mock_status_delivered: "পৌঁছেছে",
      mock_status_sent: "পাঠানো হয়েছে",
      mock_status_pending: "অপেক্ষমাণ",
      mock_queue_note: "সিম ১-এ লক করা। সিম খুলে গেলে বা ব্যাচ লিমিট পূর্ণ হলে অটো-পজ হবে।",
      mock_import_label: "contacts_sample.csv · ৩টি সারি ম্যাপ করা",
      mock_import_zero_chip: "017… অক্ষুণ্ণ",
      mock_import_note: "কিউতে দেওয়ার আগে প্রিভিউ ও এডিট করুন। ইম্পোর্টের পর কখনোই অটো-সেন্ড করে না।",

      features_kicker: "সক্ষমতা",
      features_title: "নির্ভরযোগ্য অফলাইন SMS ক্যাম্পেইনের জন্য তৈরি",
      features_sub:
        "সবকিছুই আপনার ফোনের লোকাল Room SQLite ডাটাবেসে চলে — দ্রুত, নিরাপদ ও সম্পূর্ণ স্বচ্ছ।",
      feat_1_title: "Excel, ODS ও CSV ইম্পোর্ট",
      feat_1_desc:
        "বাংলা UTF-8 সাপোর্টসহ ৫,০০০ সারি (৫০ MB) পর্যন্ত .xls, .xlsx, .ods ও .csv ফাইল ইম্পোর্ট করুন। অটো কলাম ম্যাপিং, সায়েন্টিফিক নোটেশন প্রতিরোধ ও ইনলাইন প্রিভিউ এডিটিং সুবিধা আছে।",
      feat_2_title: "কনট্যাক্ট ও কাস্টম লিস্ট",
      feat_2_desc:
        "ফোন নম্বর টেক্সট হিসেবে সেভ হওয়ায় বাংলাদেশের 013–019 নম্বরের শুরুর শূন্য অক্ষুণ্ণ থাকে। READ_CONTACTS পারমিশন ছাড়াই ACTION_PICK দিয়ে ফোন কনট্যাক্ট যোগ করুন, আনলিমিটেড লিস্ট তৈরি ও ডুপ্লিকেট ছাড়া মার্জ করুন।",
      feat_3_title: "৫টি সোর্স, টেমপ্লেট ও রিমাইন্ডার",
      feat_3_desc:
        "সব কনট্যাক্ট, কাস্টম লিস্ট, বাছাই করা কনট্যাক্ট, পেস্ট নম্বর (বাংলা অঙ্কসহ) বা স্প্রেডশিট ইম্পোর্ট থেকে ক্যাম্পেইন বানান। টেমপ্লেট সেভ, GSM-7 / UCS-2 সেগমেন্ট, কাস্টম কারেন্সিসহ (৳, $, €, SAR বা নিজের প্রতীক) খরচের হিসাব এবং অফলাইন রিমাইন্ডার সুবিধা।",
      feat_4_title: "সিঙ্গেল-সিম ১-বাই-১ সেন্ডিং",
      feat_4_desc:
        "নির্ধারিত বিরতি, র‍্যান্ডমাইজেশন ও অটো-পজ ব্যাচ লিমিটসহ (এক সাথে সর্বোচ্চ ৫০০টি SMS; বড় লিস্টের জন্য যেকোনো সময় Resume করা যায়) এক সময়ে একটি করে SMS পাঠায়। একটি সিমেই লক থাকে, SMS_SENT ও SMS_DELIVERED আলাদাভাবে ট্র্যাক করে এবং কখনোই নিজে থেকে সিম বদলায় না।",
      feat_5_title: "নিরাপদ রিকভারি ও FAILED রিট্রাই",
      feat_5_desc:
        "Pause/Resume নোটিফিকেশন কন্ট্রোলসহ dataSync ফোরগ্রাউন্ড সার্ভিসে চলে। ফোন রিস্টার্ট বা ক্র্যাশ হলে SENDING সারি UNKNOWN হিসেবে চিহ্নিত হয় এবং ক্যাম্পেইন পজ থাকে — ডুপ্লিকেট মেসেজ অটো-রিসেন্ড হয় না।",
      feat_6_title: "রিপোর্ট, লগ ও লোকাল ব্যাকআপ",
      feat_6_desc:
        "ইংরেজি ও বাংলা ভাষা তাৎক্ষণিক বদলান, Sent/Failed/Pending/Unknown ফিল্টার করুন, CSV ও মাল্টি-শিট XLSX রিপোর্ট এক্সপোর্ট করুন, ফোন-রেডাক্টেড ডিবাগ লগ শেয়ার করুন এবং WAL-চেকপয়েন্টেড ডাটাবেস ব্যাকআপ/রিস্টোর করুন।",

      workflow_kicker: "কীভাবে কাজ করে",
      workflow_title: "লিস্ট থেকে মেসেজ পাঠানো — ৪টি সহজ ধাপ",
      workflow_sub:
        "প্রতিটি ক্যাম্পেইনের আগে প্রিভিউ ও কনফার্মেশন লাগে, তাই ভুলবশত কখনো কোনো মেসেজ চলে যায় না।",
      step_1_title: "ইম্পোর্ট বা বাছাই",
      step_1_desc:
        "স্প্রেডশিট লোড করুন, নম্বর পেস্ট করুন, ফোন কনট্যাক্ট বাছাই করুন অথবা একটি কাস্টম লিস্ট নির্বাচন করুন।",
      step_2_title: "লিখুন ও প্রিভিউ দেখুন",
      step_2_desc:
        "{name} ভ্যারিয়েবল দিয়ে এক মেসেজ লিখুন বা সারিতে আলাদা মেসেজ দিন — লাইভ সেগমেন্ট ও খরচের হিসাবসহ।",
      step_3_title: "সিম লক ও কনফার্ম",
      step_3_desc:
        "নির্দিষ্ট সিম স্লট বেছে নিন, বাদ পড়া ডুপ্লিকেট বা ভুল নম্বর যাচাই করুন এবং Start Campaign ট্যাপ করুন।",
      step_4_title: "ট্র্যাক ও এক্সপোর্ট",
      step_4_desc:
        "নোটিফিকেশন বা ডিটেইল স্ক্রিন থেকে লাইভ অগ্রগতি দেখুন, শুধু ব্যর্থগুলো রিট্রাই করুন এবং CSV/XLSX রিপোর্ট এক্সপোর্ট করুন।",

      privacy_kicker: "প্রাইভেসি ও পারমিশন",
      privacy_title: "শূন্য INTERNET পারমিশন। আপনার তথ্য ফোন থেকে কখনোই বাইরে যায় না।",
      privacy_sub:
        "প্রতিটি রিলিজ বিল্ড CI-তে যাচাই করা হয় যেন মার্জড AndroidManifest.xml-এ android.permission.INTERNET সম্পূর্ণ অনুপস্থিত থাকে।",
      perm_col_name: "পারমিশন",
      perm_col_purpose: "কেন প্রয়োজন",
      perm_col_when: "কখন চাওয়া হয়",
      perm_send_sms: "Android-এর SmsManager ব্যবহার করে কিউ করা SMS পাঠানোর জন্য।",
      perm_phone_state: "সক্রিয় সিম শনাক্ত করে নির্বাচিত সিমে সেন্ডিং লক রাখার জন্য।",
      perm_notifications: "প্রোগ্রেস, Pause/Resume বাটন ও শিডিউল রিমাইন্ডার দেখানোর জন্য।",
      perm_fgs: "অন্য অ্যাপে গেলেও ইউজারের শুরু করা ক্যাম্পেইন নিরাপদে চালিয়ে নেওয়ার জন্য।",
      perm_boot: "রিবুটের পর থেমে থাকা ক্যাম্পেইন পজ রাখা ও রিমাইন্ডার রিশিডিউল করার জন্য (অটো-সেন্ড করে না)।",
      perm_when_send: "রানটাইম (পাঠানোর সময়)",
      perm_when_sim: "রানটাইম (সিম বাছাইয়ে)",
      perm_when_notif: "রানটাইম (API 33+)",
      perm_when_install: "ইনস্টলের সময়",
      never_title: "যে পারমিশনগুলো কখনোই চাওয়া হয় না",
      never_sub:
        "কোনো অ্যানালিটিক্স, বিজ্ঞাপন, ক্লাউড সিঙ্ক বা স্টোরেজ ডাম্প নেই — ফাইল ইম্পোর্ট ও ব্যাকআপে Android-এর নিরাপদ Storage Access Framework ব্যবহৃত হয়।",

      install_kicker: "ডাউনলোড ও তথ্য",
      install_title: "Android 8.0 বা তার নতুন ভার্সনে ইনস্টল করুন",
      install_sub:
        "GitHub Releases থেকে সরাসরি ইউনিভার্সাল APK ডাউনলোড করুন এবং চাইলে SHA-256 চেকসাম মিলিয়ে নিন।",
      install_box_title: "সর্বশেষ রিলিজ",
      release_label_version: "ভার্সন",
      release_label_published: "প্রকাশের তারিখ",
      release_label_size: "APK সাইজ",
      release_size_fallback: "ইউনিভার্সাল APK",
      install_step_1: "নিচের বাটন থেকে MsgFlow ইউনিভার্সাল .apk ফাইলটি ডাউনলোড করুন।",
      install_step_2: "ডাউনলোড করা ফাইলটি খুলে প্রয়োজনে অজানা উৎস থেকে ইনস্টল করার অনুমতি দিন।",
      install_step_3: "ক্যাম্পেইন শুরু করার সময়ই কেবল SMS, Phone ও Notification পারমিশন দিন।",
      install_btn_apk: "ইউনিভার্সাল APK ডাউনলোড",
      install_btn_releases: "সব রিলিজ ও SHA-256",
      sample_contacts: "contacts_sample.csv",
      sample_campaign: "campaign_sample.csv",
      install_note:
        "সাইনিং নোট: অস্থায়ী CI কী দিয়ে সাইন করা বিল্ড আপডেট করতে নতুন কী থাকলে আগে Settings → Backup Database থেকে ব্যাকআপ নিয়ে পুরনো APK আনইনস্টল করতে হতে পারে।",

      specs_title: "টেকনিক্যাল তথ্য",
      spec_package: "প্যাকেজ আইডি",
      spec_version: "টার্গেট / মিনিমাম SDK",
      spec_stack: "ভাষা ও UI",
      spec_db: "লোকাল ডাটাবেস",
      spec_excel: "স্প্রেডশিট ইঞ্জিন",
      spec_langs: "ভাষা সাপোর্ট",
      spec_license: "লাইসেন্স",

      faq_kicker: "প্রশ্নোত্তর",
      faq_title: "সাধারণ কিছু প্রশ্ন",
      faq_1_q: "MsgFlow কি আমার কনট্যাক্ট বা SMS কোনো সার্ভারে আপলোড করে?",
      faq_1_a:
        "না। অ্যাপটিতে android.permission.INTERNET পারমিশনই নেই। সব কনট্যাক্ট, টেমপ্লেট, কিউ, হিস্ট্রি ও ব্যাকআপ সম্পূর্ণভাবে আপনার ফোনেই থাকে।",
      faq_2_q: "সাইডলোড APK ইনস্টল করলে Google Play Protect সতর্কতা দেখায় কেন?",
      faq_2_a:
        "Play Store-এর বাইরে থেকে ইনস্টল করা কোনো অ্যাপে SEND_SMS ও READ_PHONE_STATE পারমিশন থাকলে — বিশেষ করে অস্থায়ী CI কী দিয়ে সাইন হলে — অ্যাপ সম্পূর্ণ অফলাইন ও ওপেন-সোর্স হলেও Play Protect অটোমেটেড সতর্কতা দেখাতে পারে। GitHub-এ সম্পূর্ণ সোর্স কোড, CI লগ ও SHA-256 চেকসাম যাচাই করে নিতে পারেন।",
      faq_3_q: "017… ধরনের বাংলাদেশি নম্বরের শুরুর শূন্য কীভাবে অক্ষুণ্ণ থাকে?",
      faq_3_a:
        "সব ফোন নম্বর Room SQLite-এ টেক্সট স্ট্রিং হিসেবে সেভ করা হয়। স্প্রেডশিট ইম্পোর্টে Apache POI-এর NumberToTextConverter সায়েন্টিফিক নোটেশন এড়িয়ে চলে এবং বাদ পড়া শুরুর শূন্য স্বয়ংক্রিয়ভাবে ফিরিয়ে আনে।",
      faq_4_q: "মেসেজ পাঠানোর মাঝে ফোন রিস্টার্ট বা সিম খুলে গেলে কী হবে?",
      faq_4_a:
        "লক করা সিম চলে গেলে MsgFlow অন্য সিমে না গিয়ে সাথে সাথে পজ হয়ে যায়। রিবুট বা ক্র্যাশ হলে চলমান SENDING সারি UNKNOWN হিসেবে চিহ্নিত হয় এবং ক্যাম্পেইন PAUSED থাকে — ফলে ডুপ্লিকেট মেসেজ কখনোই অটো-রিসেন্ড হয় না।",
      faq_5_q: "ডাটা ব্যাকআপ বা নিরাপদ আপডেট কীভাবে করব?",
      faq_5_a:
        "Settings → Backup Database-এ গিয়ে WAL-চেকপয়েন্টেড SQLite ব্যাকআপ ফাইল সেভ করুন। নতুন ভার্সন ইনস্টলের পর Settings → Restore Database থেকে সহজেই ফিরিয়ে আনতে পারবেন।",

      footer_tagline:
        "অ্যান্ড্রয়েডের জন্য অফলাইন-ফার্স্ট স্মার্ট SMS ও কনট্যাক্ট ম্যানেজমেন্ট। শূন্য ইন্টারনেট, পূর্ণ নিয়ন্ত্রণ, ওপেন সোর্স।",
      footer_col_project: "প্রজেক্ট",
      footer_col_docs: "ডকুমেন্টেশন",
      footer_link_repo: "GitHub রিপোজিটরি",
      footer_link_releases: "রিলিজসমূহ",
      footer_link_changelog: "চেঞ্জলগ",
      footer_link_issues: "সমস্যা জানান",
      footer_link_arch: "আর্কিটেকচার",
      footer_link_schema: "ডাটাবেস স্কিমা",
      footer_link_security: "সিকিউরিটি নীতি",
      footer_link_license: "GPL-3.0 লাইসেন্স",
      footer_copy: "© 2026 Monir Hossain / MsgFlow contributors.",
      footer_gpl: "GNU GPL v3.0 বা পরবর্তী লাইসেন্সের অধীনে।"
    }
  };

  function getSaved(key) {
    try {
      return window.localStorage.getItem(key);
    } catch (_) {
      return null;
    }
  }

  function setSaved(key, val) {
    try {
      window.localStorage.setItem(key, val);
    } catch (_) {
      // Storage unavailable
    }
  }

  function applyTheme(theme) {
    const resolved = theme === "dark" ? "dark" : "light";
    document.documentElement.setAttribute("data-theme", resolved);
    const sunIcon = document.getElementById("icon-sun");
    const moonIcon = document.getElementById("icon-moon");
    if (sunIcon && moonIcon) {
      sunIcon.style.display = resolved === "dark" ? "block" : "none";
      moonIcon.style.display = resolved === "dark" ? "none" : "block";
    }
  }

  function applyLanguage(lang) {
    const code = lang === "bn" ? "bn" : "en";
    const dict = TRANSLATIONS[code];
    document.documentElement.setAttribute("lang", code);

    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const key = el.getAttribute("data-i18n");
      if (key && Object.prototype.hasOwnProperty.call(dict, key)) {
        el.textContent = dict[key];
      }
    });

    document.querySelectorAll("[data-i18n-aria]").forEach((el) => {
      const key = el.getAttribute("data-i18n-aria");
      if (key && Object.prototype.hasOwnProperty.call(dict, key)) {
        el.setAttribute("aria-label", dict[key]);
      }
    });

    const langBtn = document.getElementById("btn-lang-toggle");
    if (langBtn) {
      langBtn.textContent = dict.lang_toggle;
    }

    document.title =
      code === "bn"
        ? "MsgFlow — অফলাইন স্মার্ট SMS ও কনট্যাক্ট ম্যানেজার"
        : "MsgFlow — Offline-First Smart SMS & Contact Manager for Android";
  }

  function setupPreviewTabs() {
    const tabs = Array.from(document.querySelectorAll(".preview-tab"));
    const panels = Array.from(document.querySelectorAll(".phone-panel"));
    tabs.forEach((tab) => {
      tab.addEventListener("click", () => {
        const targetId = tab.getAttribute("data-target");
        tabs.forEach((t) => {
          const active = t === tab;
          t.classList.toggle("is-active", active);
          t.setAttribute("aria-selected", active ? "true" : "false");
        });
        panels.forEach((p) => {
          p.classList.toggle("is-active", p.id === targetId);
        });
      });
    });
  }

  function setupMobileMenu() {
    const toggle = document.getElementById("btn-menu-toggle");
    const nav = document.getElementById("mobile-nav");
    if (!toggle || !nav) return;

    toggle.addEventListener("click", () => {
      const open = nav.classList.toggle("is-open");
      toggle.setAttribute("aria-expanded", open ? "true" : "false");
    });

    nav.querySelectorAll("a").forEach((link) => {
      link.addEventListener("click", () => {
        nav.classList.remove("is-open");
        toggle.setAttribute("aria-expanded", "false");
      });
    });
  }

  function formatBytes(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "";
    const mb = bytes / (1024 * 1024);
    return mb.toFixed(1) + " MB";
  }

  function isSafeReleaseUrl(url) {
    return typeof url === "string" && url.startsWith("https://github.com/monirdhk/MsgFlow/");
  }

  async function hydrateLatestRelease() {
    const versionEl = document.getElementById("release-version");
    const dateEl = document.getElementById("release-date");
    const sizeEl = document.getElementById("release-size");
    const downloadLinks = [
      document.getElementById("btn-hero-download"),
      document.getElementById("btn-header-download"),
      document.getElementById("btn-install-download")
    ].filter(Boolean);

    try {
      const res = await fetch(RELEASES_API, {
        headers: { Accept: "application/vnd.github+json" }
      });
      if (!res.ok) return;
      const data = await res.json();

      if (versionEl && typeof data.tag_name === "string" && data.tag_name.trim()) {
        versionEl.textContent = data.tag_name.trim();
      }
      if (dateEl && typeof data.published_at === "string") {
        const parsed = new Date(data.published_at);
        if (!Number.isNaN(parsed.getTime())) {
          dateEl.textContent = parsed.toISOString().slice(0, 10);
        }
      }

      const assets = Array.isArray(data.assets) ? data.assets : [];
      const apk = assets.find(
        (a) => a && typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk")
      );
      if (apk) {
        if (sizeEl && typeof apk.size === "number") {
          const formatted = formatBytes(apk.size);
          if (formatted) sizeEl.textContent = formatted;
        }
        if (isSafeReleaseUrl(apk.browser_download_url)) {
          downloadLinks.forEach((a) => {
            a.setAttribute("href", apk.browser_download_url);
          });
        }
      } else if (isSafeReleaseUrl(data.html_url)) {
        downloadLinks.forEach((a) => {
          a.setAttribute("href", data.html_url);
        });
      }
    } catch (_) {
      downloadLinks.forEach((a) => {
        if (!a.getAttribute("href")) a.setAttribute("href", RELEASES_FALLBACK);
      });
    }
  }

  document.addEventListener("DOMContentLoaded", () => {
    const savedTheme = getSaved(STORAGE_THEME);
    const prefersDark =
      window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;
    applyTheme(savedTheme || (prefersDark ? "dark" : "light"));

    const savedLang = getSaved(STORAGE_LANG) || "en";
    applyLanguage(savedLang);

    const themeBtn = document.getElementById("btn-theme-toggle");
    if (themeBtn) {
      themeBtn.addEventListener("click", () => {
        const current = document.documentElement.getAttribute("data-theme");
        const next = current === "dark" ? "light" : "dark";
        setSaved(STORAGE_THEME, next);
        applyTheme(next);
      });
    }

    const langBtn = document.getElementById("btn-lang-toggle");
    if (langBtn) {
      langBtn.addEventListener("click", () => {
        const current = document.documentElement.getAttribute("lang");
        const next = current === "bn" ? "en" : "bn";
        setSaved(STORAGE_LANG, next);
        applyLanguage(next);
      });
    }

    setupPreviewTabs();
    setupMobileMenu();
    hydrateLatestRelease();
  });
})();
