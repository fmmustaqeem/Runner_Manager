package com.fm.runnermanager.adapters

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GitHubInputValidationTest {
    @Test
    fun acceptsConfiguredPublicClientId() {
        GitHubInputValidation.requireClientId("Iv23_exampleClientId123")
    }

    @Test
    fun rejectsBlankClientId() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            GitHubInputValidation.requireClientId("  ")
        }
        assertEquals("GitHub App Client ID is required", error.message)
    }

    @Test
    fun rejectsLineBreaksInClientId() {
        assertThrows(IllegalArgumentException::class.java) {
            GitHubInputValidation.requireClientId("client-id\nforged")
        }
        assertThrows(IllegalArgumentException::class.java) {
            GitHubInputValidation.requireClientId("client-id\rforged")
        }
    }

    @Test
    fun acceptsSafeRepositoryOwnerAndName() {
        GitHubInputValidation.requireRepositoryPathPart("fm_runner-2.0")
        GitHubInputValidation.requireRepositoryPathPart("Runner.Manager")
    }

    @Test
    fun rejectsPathTraversalAndUrlInjection() {
        listOf("", ".", "..", "../other", "owner/repo", "repo?admin=true", "repo#fragment", "repo name")
            .forEach { value ->
                assertThrows(IllegalArgumentException::class.java) {
                    GitHubInputValidation.requireRepositoryPathPart(value)
                }
            }
    }
}
