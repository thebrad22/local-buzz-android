package com.localbuzz.app.feature.admin.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.localbuzz.app.feature.admin.audit.AuditLogRoute
import com.localbuzz.app.feature.admin.component.AdminAccessGate
import com.localbuzz.app.feature.admin.config.ConfigRoute
import com.localbuzz.app.feature.admin.content.ContentRoute
import com.localbuzz.app.feature.admin.dashboard.AdminDashboardRoute
import com.localbuzz.app.feature.admin.metrics.MetricsRoute
import com.localbuzz.app.feature.admin.moderation.ModerationDetailRoute
import com.localbuzz.app.feature.admin.moderation.ModerationQueueRoute
import com.localbuzz.app.feature.admin.reports.ReportDetailRoute
import com.localbuzz.app.feature.admin.reports.ReportsQueueRoute
import com.localbuzz.app.feature.admin.users.UserDetailRoute
import com.localbuzz.app.feature.admin.users.UsersRoute
import com.localbuzz.app.feature.admin.verification.VerificationDetailRoute
import com.localbuzz.app.feature.admin.verification.VerificationQueueRoute

/**
 * Admin section graph (`ADMIN_OPERATIONS.md`). **Not registered on the
 * root `NavHost`** — that file isn't in this chunk's owned file set (see
 * `feature/admin/INTEGRATION_REQUIREMENTS.md` for the exact one-line
 * registration a future integration pass needs, mirroring how
 * `feature/account/AccountNavigation.kt`'s `accountGraph()` is wired into
 * `MainScreen.kt` today). Every screen inside is wrapped in
 * [AdminAccessGate] individually (rather than once around the whole
 * graph) so each screen can set its own `requireAdmin` — most of the
 * section is moderator-reachable, but account suspension, content
 * feature/unfeature, the audit log, operational metrics, and
 * configuration are admin-only, matching each corresponding
 * `functions/src/functions/admin/` callable's own role check exactly.
 *
 * [onOpenEvent]/[onOpenSpecial]/[onOpenBusiness]/[onOpenBuzzMessage] are
 * accepted per this chunk's brief (so an admin can jump from a
 * report/moderation item to the entity's real detail screen) but not
 * called from any route body yet — none of `feature/details/`'s existing
 * detail routes currently accept an "opened from admin" context, and
 * wiring that up isn't required for this chunk's "minimum secure
 * administration" scope. Kept as accepted parameters (unused for now)
 * rather than removed, so the signature this chunk's brief specifies is
 * exactly reproducible without a breaking change later.
 */
@Suppress("UNUSED_PARAMETER")
fun NavGraphBuilder.adminGraph(
    navController: NavHostController,
    onOpenEvent: (String) -> Unit,
    onOpenSpecial: (String) -> Unit,
    onOpenBusiness: (String) -> Unit,
    onOpenBuzzMessage: (channelId: String, messageId: String) -> Unit,
) {
    composable<AdminRoutes.Dashboard> {
        AdminAccessGate {
            AdminDashboardRoute(
                onOpenVerifications = { navController.navigate(AdminRoutes.Verifications) },
                onOpenReports = { navController.navigate(AdminRoutes.Reports) },
                onOpenModeration = { navController.navigate(AdminRoutes.Moderation) },
                onOpenUsers = { navController.navigate(AdminRoutes.Users) },
                onOpenContent = { navController.navigate(AdminRoutes.Content) },
                onOpenAuditLog = { navController.navigate(AdminRoutes.AuditLog) },
                onOpenMetrics = { navController.navigate(AdminRoutes.Metrics) },
                onOpenConfig = { navController.navigate(AdminRoutes.Config) },
            )
        }
    }
    composable<AdminRoutes.Verifications> {
        AdminAccessGate(requireAdmin = true) {
            VerificationQueueRoute(
                onNavigateBack = navController::popBackStack,
                onOpenRequest = { requestId -> navController.navigate(AdminRoutes.VerificationDetail(requestId)) },
            )
        }
    }
    composable<AdminRoutes.VerificationDetail> {
        AdminAccessGate(requireAdmin = true) {
            VerificationDetailRoute(onNavigateBack = navController::popBackStack)
        }
    }
    composable<AdminRoutes.Reports> {
        AdminAccessGate {
            ReportsQueueRoute(
                onNavigateBack = navController::popBackStack,
                onOpenReport = { reportId -> navController.navigate(AdminRoutes.ReportDetail(reportId)) },
            )
        }
    }
    composable<AdminRoutes.ReportDetail> {
        AdminAccessGate {
            ReportDetailRoute(onNavigateBack = navController::popBackStack)
        }
    }
    composable<AdminRoutes.Moderation> {
        AdminAccessGate {
            ModerationQueueRoute(
                onNavigateBack = navController::popBackStack,
                onOpenItem = { itemId -> navController.navigate(AdminRoutes.ModerationDetail(itemId)) },
            )
        }
    }
    composable<AdminRoutes.ModerationDetail> {
        AdminAccessGate {
            ModerationDetailRoute(onNavigateBack = navController::popBackStack)
        }
    }
    composable<AdminRoutes.Users> {
        AdminAccessGate(requireAdmin = true) {
            UsersRoute(
                onNavigateBack = navController::popBackStack,
                onOpenUser = { uid -> navController.navigate(AdminRoutes.UserDetail(uid)) },
            )
        }
    }
    composable<AdminRoutes.UserDetail> {
        AdminAccessGate(requireAdmin = true) {
            UserDetailRoute(onNavigateBack = navController::popBackStack)
        }
    }
    composable<AdminRoutes.Content> {
        AdminAccessGate(requireAdmin = true) {
            ContentRoute(onNavigateBack = navController::popBackStack)
        }
    }
    composable<AdminRoutes.AuditLog> {
        AdminAccessGate(requireAdmin = true) {
            AuditLogRoute(onNavigateBack = navController::popBackStack)
        }
    }
    composable<AdminRoutes.Metrics> {
        AdminAccessGate(requireAdmin = true) {
            MetricsRoute(onNavigateBack = navController::popBackStack)
        }
    }
    composable<AdminRoutes.Config> {
        AdminAccessGate(requireAdmin = true) {
            ConfigRoute(onNavigateBack = navController::popBackStack)
        }
    }
}
