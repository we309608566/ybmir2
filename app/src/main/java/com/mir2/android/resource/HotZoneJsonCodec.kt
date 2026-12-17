package com.mir2.android.resource

import com.mir2.core.scene.HotZone
import com.mir2.core.scene.LogicalHotPoint
import org.json.JSONArray
import org.json.JSONObject

/** Parses the documented hotzone JSON schema without changing its 320x200 coordinates. */
object HotZoneJsonCodec {
    fun parse(json: String): List<HotZone> {
        val trimmed = json.trimStart()
        val root = if (trimmed.startsWith("[")) {
            JSONArray(json)
        } else {
            val objectRoot = JSONObject(json)
            if (objectRoot.has("zones")) objectRoot.getJSONArray("zones")
            else JSONArray().put(objectRoot)
        }
        return buildList(root.length()) {
            for (i in 0 until root.length()) {
                val item = root.getJSONObject(i)
                val id = item.getString("id")
                val rectOrPoly = item.getString("shape")
                val shape = when (rectOrPoly) {
                    "rect" -> {
                        val r = item.getJSONArray("rect")
                        require(r.length() == 4) { "rect must contain [x,y,width,height]" }
                        HotZone.Shape.Rect(r.getDouble(0).toFloat(), r.getDouble(1).toFloat(),
                            r.getDouble(2).toFloat(), r.getDouble(3).toFloat())
                    }
                    "poly" -> {
                        val points = item.getJSONArray("points")
                        require(points.length() >= 3) { "poly requires at least three points" }
                        HotZone.Shape.Poly(buildList(points.length()) {
                            for (p in 0 until points.length()) {
                                val pair = points.getJSONArray(p)
                                require(pair.length() == 2) { "polygon point must be [x,y]" }
                                add(LogicalHotPoint(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat()))
                            }
                        })
                    }
                    else -> throw IllegalArgumentException("unsupported hotzone shape: $rectOrPoly")
                }
                add(HotZone(id, item.optInt("z", 0), item.optString("page", "main"), shape))
            }
        }
    }
}
