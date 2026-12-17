/*
 * Copyright OpenSearch Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package org.opensearch.integtest

import org.opensearch.core.rest.RestStatus
import org.opensearch.notifications.index.NotificationConfigIndex

/**
 * The access filter used to list configs for users with backend roles: shared configs plus public ones.
 * It used to be a Painless script query; this checks the replacement returns the same documents.
 */
class AccessFilterQueryIT : PluginRestTestCase() {

    private val index = "access_filter_test"

    fun `test access filter matches the same documents as the previous script query`() {
        executeRequest(
            "PUT",
            "/$index",
            """{"mappings": {"properties": {"metadata": {"properties": {"access": {"type": "keyword"}}}}}}""",
            RestStatus.OK.status
        )
        indexDoc("shared_with_role1", """{"metadata": {"access": ["role1"]}}""")
        indexDoc("shared_with_role2", """{"metadata": {"access": ["role2"]}}""")
        indexDoc("shared_with_both", """{"metadata": {"access": ["role1", "role2"]}}""")
        indexDoc("empty_access", """{"metadata": {"access": []}}""")
        indexDoc("no_access_field", """{"metadata": {}}""")

        val previousScriptQuery = """
            {"bool": {"should": [
              {"terms": {"metadata.access": ["role1"]}},
              {"script": {"script": {"source": "doc['metadata.access'] == []"}}}
            ]}}
        """
        val newQuery = NotificationConfigIndex.accessFilterQuery(listOf("role1")).toString()

        val expected = setOf("shared_with_role1", "shared_with_both", "empty_access", "no_access_field")
        assertEquals(expected, search(previousScriptQuery))
        assertEquals(expected, search(newQuery))
    }

    private fun indexDoc(id: String, source: String) {
        executeRequest("PUT", "/$index/_doc/$id?refresh=true", source, RestStatus.CREATED.status)
    }

    private fun search(query: String): Set<String> {
        val response = executeRequest("POST", "/$index/_search", """{"size": 100, "query": $query}""", RestStatus.OK.status)
        return response.getAsJsonObject("hits").getAsJsonArray("hits").map { it.asJsonObject.get("_id").asString }.toSet()
    }
}
