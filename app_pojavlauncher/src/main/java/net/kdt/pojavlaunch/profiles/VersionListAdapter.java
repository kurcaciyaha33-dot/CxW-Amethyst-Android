package net.kdt.pojavlaunch.profiles;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseExpandableListAdapter;
import android.widget.ExpandableListAdapter;
import android.widget.TextView;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.FilteredSubList;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class VersionListAdapter extends BaseExpandableListAdapter implements ExpandableListAdapter {

    private final LayoutInflater mLayoutInflater;
    private final Context mContext;
    private final JMinecraftVersionList.Version[] mVersionList;
    private final boolean mHideCustomVersions;

    private String[] mGroups;
    private List<?>[] mData;
    private String[] mInstalledVersions;
    private int mSnapshotListPosition = -1;
    private boolean showSnapshots;
    private boolean showBeta;
    private boolean showAlpha;
    private String query = "";

    public VersionListAdapter(JMinecraftVersionList.Version[] versionList, boolean hideCustomVersions, Context ctx) {
        this(versionList, hideCustomVersions, ctx, false, false, false);
    }

    public VersionListAdapter(JMinecraftVersionList.Version[] versionList, boolean hideCustomVersions, Context ctx,
                              boolean showSnapshots, boolean showBeta, boolean showAlpha) {
        mHideCustomVersions = hideCustomVersions;
        mContext = ctx;
        mVersionList = versionList;
        mLayoutInflater = (LayoutInflater) ctx.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        this.showSnapshots = showSnapshots;
        this.showBeta = showBeta;
        this.showAlpha = showAlpha;
        rebuild();
    }

    /** Rebuild groups honoring type toggles + search query. Default (all off) shows Release only. */
    public void setShowTypes(boolean snapshots, boolean beta, boolean alpha) {
        showSnapshots = snapshots;
        showBeta = beta;
        showAlpha = alpha;
        rebuild();
        notifyDataSetChanged();
    }

    public void setFilter(String newQuery) {
        query = newQuery == null ? "" : newQuery.trim().toLowerCase(Locale.US);
        rebuild();
        notifyDataSetChanged();
    }

    private boolean matches(JMinecraftVersionList.Version version) {
        return query.isEmpty() || version.id.toLowerCase(Locale.US).contains(query);
    }

    private List<JMinecraftVersionList.Version> filtered(String type) {
        List<JMinecraftVersionList.Version> source =
                new FilteredSubList<>(mVersionList, item -> item.type != null && item.type.equals(type));
        if (query.isEmpty()) return source;
        List<JMinecraftVersionList.Version> out = new ArrayList<>();
        for (JMinecraftVersionList.Version version : source) {
            if (matches(version)) out.add(version);
        }
        return out;
    }

    private void rebuild() {
        // Query installed versions
        mInstalledVersions = new File(Tools.DIR_GAME_NEW + "/versions").list();
        if (mInstalledVersions != null)
            Arrays.sort(mInstalledVersions);

        List<String> groups = new ArrayList<>();
        List<List<?>> data = new ArrayList<>();
        mSnapshotListPosition = -1;

        if (areInstalledVersionsAvailable()) {
            List<String> installed = new ArrayList<>();
            for (String version : mInstalledVersions) {
                if (query.isEmpty() || version.toLowerCase(Locale.US).contains(query)) installed.add(version);
            }
            groups.add(mContext.getString(R.string.mcl_setting_veroption_installed));
            data.add(installed);
        }
        groups.add(mContext.getString(R.string.mcl_setting_veroption_release));
        data.add(filtered("release"));
        if (showSnapshots) {
            mSnapshotListPosition = groups.size();
            groups.add(mContext.getString(R.string.mcl_setting_veroption_snapshot));
            data.add(filtered("snapshot"));
        }
        if (showBeta) {
            groups.add(mContext.getString(R.string.mcl_setting_veroption_oldbeta));
            data.add(filtered("old_beta"));
        }
        if (showAlpha) {
            groups.add(mContext.getString(R.string.mcl_setting_veroption_oldalpha));
            data.add(filtered("old_alpha"));
        }
        mGroups = groups.toArray(new String[0]);
        mData = data.toArray(new List<?>[0]);
    }

    /** Index of the Release group (for initially expanding it). */
    public int getReleaseGroupPosition() {
        for (int i = 0; i < mGroups.length; i++) {
            if (mGroups[i].equals(mContext.getString(R.string.mcl_setting_veroption_release))) return i;
        }
        return 0;
    }

    @Override
    public int getGroupCount() {
        return mGroups.length;
    }

    @Override
    public int getChildrenCount(int groupPosition) {
        return mData[groupPosition].size();
    }

    @Override
    public Object getGroup(int groupPosition) {
        return mData[groupPosition];
    }

    @Override
    public String getChild(int groupPosition, int childPosition) {
        if (isInstalledVersionSelected(groupPosition)) {
            return (String) mData[groupPosition].get(childPosition);
        }
        return ((JMinecraftVersionList.Version) mData[groupPosition].get(childPosition)).id;
    }

    @Override
    public long getGroupId(int groupPosition) {
        return groupPosition;
    }

    @Override
    public long getChildId(int groupPosition, int childPosition) {
        return childPosition;
    }

    @Override
    public boolean hasStableIds() {
        return true;
    }

    @Override
    public View getGroupView(int groupPosition, boolean isExpanded, View convertView, ViewGroup parent) {
        if (convertView == null)
            convertView = mLayoutInflater.inflate(android.R.layout.simple_expandable_list_item_1, parent, false);

        ((TextView) convertView).setText(mGroups[groupPosition]);

        return convertView;
    }

    @Override
    public View getChildView(int groupPosition, int childPosition, boolean isLastChild, View convertView, ViewGroup parent) {
        if (convertView == null)
            convertView = mLayoutInflater.inflate(android.R.layout.simple_expandable_list_item_1, parent, false);
        ((TextView) convertView).setText(getChild(groupPosition, childPosition));
        return convertView;
    }

    @Override
    public boolean isChildSelectable(int groupPosition, int childPosition) {
        return true;
    }

    public boolean isSnapshotSelected(int groupPosition) {
        return groupPosition == mSnapshotListPosition;
    }

    private boolean areInstalledVersionsAvailable() {
        if (mHideCustomVersions) return false;
        return !(mInstalledVersions == null || mInstalledVersions.length == 0);
    }

    private boolean isInstalledVersionSelected(int groupPosition) {
        return groupPosition == 0 && areInstalledVersionsAvailable();
    }
}
