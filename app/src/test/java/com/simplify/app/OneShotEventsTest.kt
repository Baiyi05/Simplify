package com.simplify.app

import com.simplify.app.data.fake.FakePaymentRepository
import com.simplify.app.data.model.Category
import com.simplify.app.ui.screens.spending.QuickAddViewModel
import com.simplify.app.ui.screens.spending.SpendingToast
import com.simplify.app.ui.screens.spending.ToastSlot
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Toasts and "done, navigate" signals must happen once. These cover the replay bug where
 * a toast left on screen reappeared after switching tabs and coming back.
 */
class OneShotEventsTest {

    @Test fun eventSentBeforeAnyoneListens_isDeliveredOnce() = runBlocking {
        val events = OneShotEvents<String>()
        events.send("imported")                 // e.g. Review import finished, Spending not open yet
        assertEquals("imported", events.flow.first())   // Spending opens: gets it
        // Switch tabs and come back: a new collector must NOT get it again.
        assertNull(withTimeoutOrNull(200) { events.flow.first() })
    }

    @Test fun eachEventIsDeliveredExactlyOnce_inOrder() = runBlocking {
        val events = OneShotEvents<Int>()
        events.send(1); events.send(2)
        assertEquals(1, events.flow.first())
        assertEquals(2, events.flow.first())
        assertNull(withTimeoutOrNull(200) { events.flow.first() })
    }

    private fun toast(id: Long, onUndo: () -> Unit = {}) = SpendingToast.Edited(id, "Shopee", onUndo)

    @Test fun leavingTheScreen_dropsTheToast_soItCannotReplay() {
        val slot = ToastSlot()
        slot.show(toast(1))
        slot.leave()                            // switched to another tab before it timed out
        assertNull(slot.visible.value)          // coming back shows nothing
    }

    @Test fun undoRunsOnce_evenWhenTappedTwice() {
        var undone = 0
        val slot = ToastSlot()
        slot.show(toast(7) { undone++ })
        slot.undo(7)
        slot.undo(7)
        assertEquals(1, undone)
        assertNull(slot.visible.value)
    }

    @Test fun dismissingAnOldToast_doesNotHideANewerOne() {
        val slot = ToastSlot()
        slot.show(toast(1))
        slot.show(toast(2))
        slot.dismiss(1)                         // the first toast's timer fires late
        assertEquals(2L, slot.visible.value?.id)
    }

    @Test fun doubleTapOnSave_savesOnce_andSignalsDoneOnce() = runBlocking {
        val before = FakePaymentRepository.payments.value.size
        val vm = QuickAddViewModel()
        vm.onAmount("6.50")
        vm.onCategory(Category.Food)
        vm.save()
        vm.save()
        assertEquals(before + 1, FakePaymentRepository.payments.value.size)
        assertEquals(Unit, vm.done.flow.first())
        assertNull(withTimeoutOrNull(200) { vm.done.flow.first() })
    }
}
