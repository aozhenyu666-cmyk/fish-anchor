package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable maintenance window policy:
 * - Protected lock/freeze/free-window/tool-list/strict-judge settings can ONLY be modified
 *   during initial unsealed onboarding OR inside the daily maintenance window (default 22:00–22:30).
 */
object MaintenanceWindowPolicy {
    fun isInMaintenanceWindow(minuteOfDay: Int, config: AnchorConfig): Boolean {
        val m = minuteOfDay.coerceIn(0, 1439)
        val start = config.maintenanceStartMin.coerceIn(0, 1439)
        val end = config.maintenanceEndMin.coerceIn(0, 1439)
        return if (start <= end) {
            m in start..end
        } else {
            m >= start || m <= end
        }
    }

    fun canEditProtectedSettings(minuteOfDay: Int, config: AnchorConfig): Boolean =
        !config.onboardingSealed || isInMaintenanceWindow(minuteOfDay, config)

    fun enforceProtectedUpdate(
        oldCfg: AnchorConfig,
        newCfg: AnchorConfig,
        minuteOfDay: Int,
    ): Pair<AnchorConfig, Boolean> {
        val normOld = oldCfg.normalized()
        val normNew = newCfg.normalized()
        if (canEditProtectedSettings(minuteOfDay, normOld)) {
            return normNew to false
        }
        val protectedChanged = normNew.lockEnabled != normOld.lockEnabled ||
            normNew.pureBrickMode != normOld.pureBrickMode ||
            normNew.shizukuFreezeEnabled != normOld.shizukuFreezeEnabled ||
            normNew.scheduledSilenceMinutes != normOld.scheduledSilenceMinutes ||
            normNew.freezeBlacklistPackages != normOld.freezeBlacklistPackages ||
            normNew.grayZonePackages != normOld.grayZonePackages ||
            normNew.toolWhitelistPackages != normOld.toolWhitelistPackages ||
            normNew.freeWindows != normOld.freeWindows ||
            normNew.nightHardLockStartMin != normOld.nightHardLockStartMin ||
            normNew.nightHardLockEndMin != normOld.nightHardLockEndMin ||
            normNew.judgeStrictDoubleCheck != normOld.judgeStrictDoubleCheck ||
            normNew.maintenanceStartMin != normOld.maintenanceStartMin ||
            normNew.maintenanceEndMin != normOld.maintenanceEndMin ||
            normNew.onboardingSealed != normOld.onboardingSealed ||
            normNew.whitelistOnlyFreezeMode != normOld.whitelistOnlyFreezeMode ||
            normNew.autoFreezeNewInstalls != normOld.autoFreezeNewInstalls ||
            normNew.deviceOwnerUninstallBlock != normOld.deviceOwnerUninstallBlock ||
            normNew.examHardCapMin != normOld.examHardCapMin

        val sanitized = normNew.copy(
            lockEnabled = normOld.lockEnabled,
            pureBrickMode = normOld.pureBrickMode,
            shizukuFreezeEnabled = normOld.shizukuFreezeEnabled,
            scheduledSilenceMinutes = normOld.scheduledSilenceMinutes,
            freezeBlacklistPackages = normOld.freezeBlacklistPackages,
            grayZonePackages = normOld.grayZonePackages,
            toolWhitelistPackages = normOld.toolWhitelistPackages,
            freeWindows = normOld.freeWindows,
            nightHardLockStartMin = normOld.nightHardLockStartMin,
            nightHardLockEndMin = normOld.nightHardLockEndMin,
            judgeStrictDoubleCheck = normOld.judgeStrictDoubleCheck,
            maintenanceStartMin = normOld.maintenanceStartMin,
            maintenanceEndMin = normOld.maintenanceEndMin,
            onboardingSealed = normOld.onboardingSealed,
            whitelistOnlyFreezeMode = normOld.whitelistOnlyFreezeMode,
            autoFreezeNewInstalls = normOld.autoFreezeNewInstalls,
            deviceOwnerUninstallBlock = normOld.deviceOwnerUninstallBlock,
            examHardCapMin = normOld.examHardCapMin,
        )
        return sanitized to protectedChanged
    }
}
