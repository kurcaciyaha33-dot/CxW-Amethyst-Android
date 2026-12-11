package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Edition page shell mirroring desktop EditionPage: brand header with the
 * edition accent color, underline tab row in desktop order, and a content
 * stack whose tabs are the desktop tabs for that edition.
 */
public class CxwEditionFragment extends Fragment {
    public static final String TAG = "CXW_EDITION";
    private static final String ARG_EDITION = "edition";

    private interface FragmentFactory {
        Fragment create();
    }

    private static class TabDef {
        final String key;
        final int titleRes;
        final FragmentFactory factory;

        TabDef(String key, int titleRes, FragmentFactory factory) {
            this.key = key;
            this.titleRes = titleRes;
            this.factory = factory;
        }
    }

    private LinearLayout tabsLayout;
    private final List<Button> tabButtons = new ArrayList<>();
    private List<TabDef> tabs = new ArrayList<>();
    private int selectedIndex = -1;

    public CxwEditionFragment() {
        super(R.layout.fragment_cxw_edition);
    }

    public static Bundle argsFor(String edition) {
        Bundle args = new Bundle();
        args.putString(ARG_EDITION, edition);
        return args;
    }

    public static CxwEditionFragment newInstance(String edition) {
        CxwEditionFragment fragment = new CxwEditionFragment();
        fragment.setArguments(argsFor(edition));
        return fragment;
    }

    public String getEdition() {
        return getArguments() != null ? getArguments().getString(ARG_EDITION, "home") : "home";
    }

    private static Fragment info(int titleRes, int bodyRes, int buttonRes, String url) {
        return CxwInfoFragment.newInstance(titleRes, bodyRes, buttonRes, url);
    }

    private static Fragment infoHero(int titleRes, int bodyRes, int buttonRes, String url, int imageRes) {
        return CxwInfoFragment.newInstance(titleRes, bodyRes,
                new int[]{buttonRes}, new String[]{url}, new String[]{null}, imageRes);
    }

    private static String bedrockFolder(String kind) {
        return new File(Environment.getExternalStorageDirectory(),
                "Android/data/com.mojang.minecraftpe/files/games/com.mojang/" + kind).getAbsolutePath();
    }

    private static List<TabDef> tabsFor(String edition) {
        List<TabDef> defs = new ArrayList<>();
        switch (edition) {
            case "java":
                defs.add(new TabDef("play", R.string.tab_play_title, CxwJavaPlayFragment::new));
                defs.add(new TabDef("installations", R.string.cxw_inst_title, CxwInstallationsFragment::new));
                defs.add(new TabDef("realms", R.string.cxw_page_realms_title, () -> info(
                        R.string.cxw_page_realms_title, R.string.cxw_page_realms_body,
                        R.string.cxw_page_realms_btn, "https://www.minecraft.net/en-us/realms")));
                defs.add(new TabDef("skins", R.string.cxw_skins_title, CxwSkinsFragment::new));
                defs.add(new TabDef("patch", R.string.cxw_patch_title,
                        () -> CxwNewsFragment.newInstance("javaPatchNotes.json", R.string.cxw_patch_title)));
                defs.add(new TabDef("mods", R.string.cxw_mods_title, CxwModsFragment::new));
                break;
            case "rust":
                defs.add(new TabDef("play", R.string.tab_play_title, () -> infoHero(
                        R.string.cxw_nav_rust, R.string.cxw_page_rust_body, R.string.cxw_page_rust_btn,
                        "https://github.com/kurcaciyaha33-dot/CxW-Launcher", R.drawable.cxw_slide_rust)));
                break;
            case "bedrock":
                defs.add(new TabDef("play", R.string.tab_play_title, CxwBedrockFragment::new));
                defs.add(new TabDef("installations", R.string.cxw_inst_title, () -> info(
                        R.string.cxw_nav_bedrock, R.string.cxw_page_bedrock_inst_body,
                        R.string.cxw_bedrock_store, "https://play.google.com/store/apps/details?id=com.mojang.minecraftpe")));
                defs.add(new TabDef("realms", R.string.cxw_page_realms_title, () -> info(
                        R.string.cxw_page_realms_title, R.string.cxw_page_realms_body,
                        R.string.cxw_page_realms_btn, "https://www.minecraft.net/en-us/realms")));
                defs.add(new TabDef("skins", R.string.cxw_skins_title, CxwSkinsFragment::new));
                defs.add(new TabDef("addon", R.string.cxw_page_addon_title, () -> CxwInfoFragment.newInstance(
                        R.string.cxw_page_addon_title, R.string.cxw_page_addon_body,
                        new int[]{R.string.cxw_addon_behavior, R.string.cxw_addon_resource,
                                R.string.cxw_addon_curseforge, R.string.cxw_addon_mcpedl},
                        new String[]{null, null,
                                "https://www.curseforge.com/minecraft-bedrock", "https://mcpedl.com"},
                        new String[]{bedrockFolder("behavior_packs"), bedrockFolder("resource_packs"), null, null},
                        0)));
                defs.add(new TabDef("patch", R.string.cxw_patch_title,
                        () -> CxwNewsFragment.newInstance("bedrockPatchNotes.json", R.string.cxw_bedrock_patch_title)));
                break;
            case "dungeons2":
                defs.add(new TabDef("play", R.string.tab_play_title, () -> infoHero(
                        R.string.cxw_nav_dungeons2, R.string.cxw_page_dungeons2_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-dungeons-ii",
                        R.drawable.cxw_slide_dungeons2)));
                defs.add(new TabDef("faq", R.string.cxw_page_faq_title, () -> info(
                        R.string.cxw_nav_dungeons2, R.string.cxw_page_faq_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-dungeons-ii")));
                defs.add(new TabDef("installation", R.string.cxw_page_installation_title, () -> info(
                        R.string.cxw_nav_dungeons2, R.string.cxw_page_dungeons2_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-dungeons-ii")));
                defs.add(new TabDef("patch", R.string.cxw_patch_title, () -> info(
                        R.string.cxw_patch_title, R.string.cxw_page_patch_soon, 0, null)));
                break;
            case "dungeons":
                defs.add(new TabDef("play", R.string.tab_play_title, () -> infoHero(
                        R.string.cxw_nav_dungeons, R.string.cxw_page_dungeons_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-dungeons",
                        R.drawable.cxw_slide_dungeons)));
                defs.add(new TabDef("dlc", R.string.cxw_page_dlc_title, () -> info(
                        R.string.cxw_nav_dungeons, R.string.cxw_page_dlc_body, 0, null)));
                defs.add(new TabDef("faq", R.string.cxw_page_faq_title, () -> info(
                        R.string.cxw_nav_dungeons, R.string.cxw_page_faq_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-dungeons")));
                defs.add(new TabDef("installation", R.string.cxw_page_installation_title, () -> info(
                        R.string.cxw_nav_dungeons, R.string.cxw_page_dungeons_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-dungeons")));
                defs.add(new TabDef("patch", R.string.cxw_patch_title, () -> info(
                        R.string.cxw_patch_title, R.string.cxw_page_patch_soon, 0, null)));
                break;
            case "legends":
                defs.add(new TabDef("play", R.string.tab_play_title, () -> infoHero(
                        R.string.cxw_nav_legends, R.string.cxw_page_legends_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-legends",
                        R.drawable.cxw_slide_legends)));
                defs.add(new TabDef("faq", R.string.cxw_page_faq_title, () -> info(
                        R.string.cxw_nav_legends, R.string.cxw_page_faq_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-legends")));
                defs.add(new TabDef("installation", R.string.cxw_page_installation_title, () -> info(
                        R.string.cxw_nav_legends, R.string.cxw_page_legends_body,
                        R.string.cxw_page_store_btn, "https://www.minecraft.net/en-us/about-legends")));
                defs.add(new TabDef("patch", R.string.cxw_patch_title, () -> info(
                        R.string.cxw_patch_title, R.string.cxw_page_patch_soon, 0, null)));
                break;
            case "home":
            default:
                defs.add(new TabDef("play", R.string.tab_play_title, CxwHomePlayFragment::new));
                defs.add(new TabDef("news", R.string.cxw_nav_news,
                        () -> CxwNewsFragment.newInstance("news.json")));
                defs.add(new TabDef("javapatch", R.string.cxw_patch_title,
                        () -> CxwNewsFragment.newInstance("javaPatchNotes.json", R.string.cxw_patch_title)));
                defs.add(new TabDef("bedrockpatch", R.string.cxw_bedrock_patch_title,
                        () -> CxwNewsFragment.newInstance("bedrockPatchNotes.json", R.string.cxw_bedrock_patch_title)));
                break;
        }
        return defs;
    }

    private String brandFor(String edition) {
        switch (edition) {
            case "java": return "MINECRAFT: JAVA EDITION";
            case "rust": return "MINECRAFT: JAVA EDITION · RUST REWRITE";
            case "bedrock": return "MINECRAFT BEDROCK";
            case "dungeons2": return "MINECRAFT DUNGEONS II";
            case "dungeons": return "MINECRAFT DUNGEONS";
            case "legends": return "MINECRAFT LEGENDS";
            case "home":
            default: return "CXW LAUNCHER";
        }
    }

    private int accentFor(String edition) {
        switch (edition) {
            case "dungeons2":
            case "dungeons": return R.color.cxw_gold;
            case "legends": return R.color.cxw_blue;
            default: return R.color.cxw_green_light;
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        String edition = getEdition();
        TextView brand = view.findViewById(R.id.cxw_edition_brand);
        brand.setText(brandFor(edition));
        brand.setTextColor(getResources().getColor(accentFor(edition)));

        tabsLayout = view.findViewById(R.id.cxw_edition_tabs);
        tabs = tabsFor(edition);
        tabButtons.clear();
        tabsLayout.removeAllViews();
        for (int i = 0; i < tabs.size(); i++) {
            final int index = i;
            Button tab = new Button(requireContext(), null, R.style.CxwEditionTab);
            tab.setText(tabs.get(i).titleRes);
            tab.setOnClickListener(v -> selectTab(index));
            tabsLayout.addView(tab);
            tabButtons.add(tab);
        }
        selectTab(0);
    }

    public void selectTab(int index) {
        if (tabs.isEmpty() || index < 0 || index >= tabs.size()) return;
        selectedIndex = index;
        for (int i = 0; i < tabButtons.size(); i++) {
            Button button = tabButtons.get(i);
            boolean selected = i == index;
            button.setSelected(selected);
            button.setTypeface(selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            button.setTextColor(getResources().getColor(
                    selected ? R.color.cxw_text : R.color.cxw_subtle));
        }
        TabDef def = tabs.get(index);
        getChildFragmentManager().beginTransaction()
                .replace(R.id.cxw_edition_content, def.factory.create(), def.key)
                .commit();
    }

    public void selectTabByKey(String key) {
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).key.equals(key)) {
                selectTab(i);
                return;
            }
        }
    }
}
