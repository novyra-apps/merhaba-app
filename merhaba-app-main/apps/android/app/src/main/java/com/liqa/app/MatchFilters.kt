package com.liqa.app

import org.json.JSONArray
import org.json.JSONObject

/** Matching filters chosen by the user. Sent to the server with `find`; the server applies them to both sides. */
data class MatchFilters(
    val gender: String = "any",           // any | male | female
    val region: String = "world",
    val localOnly: Boolean = false,        // only people whose country equals mine
    val countriesInclude: Set<String> = emptySet(),
    val countriesExclude: Set<String> = emptySet(),
    val languages: Set<String> = emptySet(),
) {
    val isDefault get() = this == MatchFilters()

    /** Number of active filters, for the badge on the filter button. */
    val activeCount get() = listOf(
        gender != "any", region != "world", localOnly,
        countriesInclude.isNotEmpty(), countriesExclude.isNotEmpty(), languages.isNotEmpty()
    ).count { it }

    fun toJson(): JSONObject = JSONObject()
        .put("genderFilter", gender).put("regionFilter", region).put("localOnly", localOnly)
        .put("countriesInclude", JSONArray(countriesInclude.sorted()))
        .put("countriesExclude", JSONArray(countriesExclude.sorted()))
        .put("languages", JSONArray(languages.sorted()))

    /** Remove contradictions: a country cannot be both favoured and excluded (exclusion wins, as on the server). */
    fun normalized(): MatchFilters = copy(countriesInclude = countriesInclude - countriesExclude)

    companion object {
        private fun set(a: JSONArray?): Set<String> =
            if (a == null) emptySet() else (0 until a.length()).map { a.getString(it) }.toSet()

        fun fromJson(o: JSONObject?): MatchFilters = if (o == null) MatchFilters() else MatchFilters(
            gender = o.optString("genderFilter", "any").let { if (it in listOf("any", "male", "female")) it else "any" },
            region = o.optString("regionFilter", "world"),
            localOnly = o.optBoolean("localOnly", false),
            countriesInclude = set(o.optJSONArray("countriesInclude")),
            countriesExclude = set(o.optJSONArray("countriesExclude")),
            languages = set(o.optJSONArray("languages")),
        ).normalized()
    }
}
