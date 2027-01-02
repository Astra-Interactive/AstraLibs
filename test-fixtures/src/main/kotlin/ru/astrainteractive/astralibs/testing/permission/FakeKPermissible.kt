package ru.astrainteractive.astralibs.testing.permission

import ru.astrainteractive.astralibs.server.permission.KPermissible
import ru.astrainteractive.astralibs.server.permission.Permission

/**
 * In-memory [KPermissible] for unit tests.
 *
 * Checks exact string equality against [Permission.value] for [hasPermission], and resolves
 * [permissionSizes] from both explicit [permissionSizes] entries and `<permission.value>.<int>`
 * nodes in [grantedPermissions].
 */
public open class FakeKPermissible(
    grantedPermissions: Set<String> = emptySet(),
    permissionSizes: Map<String, Int> = emptyMap()
) : KPermissible {
    private val grantedPermissions: MutableSet<String> = grantedPermissions.toMutableSet()
    private val permissionSizes: MutableMap<String, Int> = permissionSizes.toMutableMap()

    /** Grants the exact permission node string. */
    public fun grant(permission: String) {
        grantedPermissions.add(permission)
    }

    /** Grants [permission] using its [Permission.value]. */
    public fun grant(permission: Permission) {
        grantedPermissions.add(permission.value)
    }

    /** Revokes the exact permission node string. */
    public fun revoke(permission: String) {
        grantedPermissions.remove(permission)
    }

    /** Revokes [permission] using its [Permission.value]. */
    public fun revoke(permission: Permission) {
        grantedPermissions.remove(permission.value)
    }

    /** Sets an explicit numeric size for [permission]. */
    public fun setPermissionSize(permission: String, size: Int) {
        permissionSizes[permission] = size
    }

    /** Sets an explicit numeric size for [permission] using its [Permission.value]. */
    public fun setPermissionSize(permission: Permission, size: Int) {
        permissionSizes[permission.value] = size
    }

    /** Removes any explicit numeric size registered for [permission]. */
    public fun clearPermissionSize(permission: String) {
        permissionSizes.remove(permission)
    }

    /** Removes any explicit numeric size registered for [permission] using its [Permission.value]. */
    public fun clearPermissionSize(permission: Permission) {
        permissionSizes.remove(permission.value)
    }

    override fun hasPermission(permission: Permission): Boolean {
        return permission.value in grantedPermissions
    }

    override fun maxPermissionSize(permission: Permission): Int? {
        return permissionSizes(permission).maxOrNull()
    }

    override fun minPermissionSize(permission: Permission): Int? {
        return permissionSizes(permission).minOrNull()
    }

    override fun permissionSizes(permission: Permission): List<Int> {
        val prefix = "${permission.value}."
        val fromGranted = grantedPermissions.mapNotNull { key ->
            if (key.startsWith(prefix)) {
                key.removePrefix(prefix).toIntOrNull()
            } else {
                null
            }
        }
        val explicitSize = permissionSizes[permission.value]
        return if (explicitSize != null) {
            fromGranted + explicitSize
        } else {
            fromGranted
        }
    }
}
