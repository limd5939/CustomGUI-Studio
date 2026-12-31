package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.util.Map;

/** Runtime readers use the immutable snapshot of what was applied to the screen, not the staging buffer. */
final class AppliedRows {
    private AppliedRows(){}
    static Map<String,DynamicListApi.Snapshot> capture(Map<String,DynamicListApi.Snapshot> staging){
        return staging==null?Map.of():Map.copyOf(staging);
    }
    static DynamicListApi.Row find(Map<String,DynamicListApi.Snapshot> applied,String container,String id){
        if(applied==null||container==null||id==null)return null;
        var snapshot=applied.get(container);
        return snapshot==null?null:snapshot.rows().stream().filter(row->id.equals(row.id())).findFirst().orElse(null);
    }
}
