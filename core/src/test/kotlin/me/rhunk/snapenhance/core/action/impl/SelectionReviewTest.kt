package me.rhunk.snapenhance.core.action.impl

import org.junit.Assert.*
import org.junit.Test

class SelectionReviewTest {
    private val contacts = listOf("a" to "Alice", "b" to "Bob")
    @Test fun hiddenEntryBlocksConfirmation() {
        assertNull(SelectionReview.create(listOf("a", "b"), contacts.takeLast(1)))
    }
    @Test fun emptyOrAmbiguousListsFailClosed() {
        assertNull(SelectionReview.create(emptyList(), contacts))
        assertNull(SelectionReview.create(listOf("a", "a"), contacts))
        assertNull(SelectionReview.create(listOf("a"), contacts + ("a" to "Someone else")))
        assertNull(SelectionReview.create(listOf(""), contacts))
    }
    @Test fun reviewIsIndependentFromLaterSelection() {
        val ids = mutableListOf("b", "a")
        val review = SelectionReview.create(ids, contacts)!!
        ids.remove("a")
        assertEquals(listOf("Bob", "Alice"), review.labels)
        assertEquals(listOf("b", "a"), review.ids)
        assertNotEquals(review, SelectionReview.create(ids, contacts))
    }
    @Test fun visibleOrderDoesNotChangeRecipients() {
        val ids = listOf("a", "b")
        assertEquals(SelectionReview.create(ids, contacts), SelectionReview.create(ids, contacts.reversed()))
    }
}
