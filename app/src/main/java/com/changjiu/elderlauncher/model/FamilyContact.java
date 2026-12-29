package com.changjiu.elderlauncher.model;

import org.json.JSONException;
import org.json.JSONObject;

public class FamilyContact {
    public String id;
    public String name;
    public String phone;
    public int ringColor;
    public String avatarPath;
    public boolean isSos;
    public int presetAvatarIndex; // 0=儿子, 1=女儿, 2=老伴, 3=医生/亲友

    public FamilyContact(String id, String name, String phone, int ringColor, String avatarPath, boolean isSos, int presetAvatarIndex) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.ringColor = ringColor;
        this.avatarPath = avatarPath != null ? avatarPath : "";
        this.isSos = isSos;
        this.presetAvatarIndex = presetAvatarIndex;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("name", name);
        obj.put("phone", phone);
        obj.put("ringColor", ringColor);
        obj.put("avatarPath", avatarPath);
        obj.put("isSos", isSos);
        obj.put("presetAvatarIndex", presetAvatarIndex);
        return obj;
    }

    public static FamilyContact fromJson(JSONObject obj) {
        return new FamilyContact(
                obj.optString("id", String.valueOf(System.currentTimeMillis())),
                obj.optString("name", "家人"),
                obj.optString("phone", ""),
                obj.optInt("ringColor", 0xFF4ADE80),
                obj.optString("avatarPath", ""),
                obj.optBoolean("isSos", true),
                obj.optInt("presetAvatarIndex", 0)
        );
    }
}
