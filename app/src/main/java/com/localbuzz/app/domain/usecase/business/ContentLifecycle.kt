package com.localbuzz.app.domain.usecase.business

import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.SpecialStatus

/**
 * Pure allowed-transition tables for the dashboard's Draft/Published/Expired
 * tab actions (Publish, Unpublish, Duplicate, Soft-delete). Duplicate is
 * allowed from any non-removed state (it creates a brand-new draft, it
 * never mutates the source). Soft-delete ("remove") is a one-way transition
 * out of every other state.
 */
object ContentLifecycle {

    fun canPublishEvent(status: EventStatus): Boolean = status == EventStatus.DRAFT || status == EventStatus.UNPUBLISHED
    fun canUnpublishEvent(status: EventStatus): Boolean = status == EventStatus.PUBLISHED
    fun canDuplicateEvent(status: EventStatus): Boolean = status != EventStatus.REMOVED
    fun canDeleteEvent(status: EventStatus): Boolean = status != EventStatus.REMOVED
    fun canEditEvent(status: EventStatus): Boolean = status != EventStatus.REMOVED

    fun canPublishSpecial(status: SpecialStatus): Boolean = status == SpecialStatus.DRAFT || status == SpecialStatus.UNPUBLISHED
    fun canUnpublishSpecial(status: SpecialStatus): Boolean = status == SpecialStatus.PUBLISHED
    fun canDuplicateSpecial(status: SpecialStatus): Boolean = status != SpecialStatus.REMOVED
    fun canDeleteSpecial(status: SpecialStatus): Boolean = status != SpecialStatus.REMOVED
    fun canEditSpecial(status: SpecialStatus): Boolean = status != SpecialStatus.REMOVED

    /** Business status transitions an owner/manager may request — `suspended`
     * and `deleted` are never reachable client-side (SECURITY.md: only an
     * admin can suspend; hard delete never happens, only soft `inactive`).
     * Blocked entirely today pending the `firestore.rules` change documented
     * in `feature/business/INTEGRATION_REQUIREMENTS.md` (owner cannot
     * currently write `status` at all — see that doc). */
    fun canPublishBusiness(status: BusinessStatus): Boolean = status == BusinessStatus.DRAFT || status == BusinessStatus.INACTIVE
    fun canDeactivateBusiness(status: BusinessStatus): Boolean = status == BusinessStatus.ACTIVE
}
