package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.LinkedDeviceInfo
import com.example.data.entity.BusinessProfile
import com.example.data.entity.CustomerParty
import com.example.ui.VyaparTab
import com.example.ui.components.formatLinkedDeviceBanner
import com.example.ui.components.switchableBusinessesForDevice
import com.example.util.NotificationDeepLink
import com.example.util.NotificationRouteTarget
import com.example.util.WifiPairingManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiDeviceAndDeepLinkTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        DeviceRegistrationManager.clearRegistration(context)
        context.getSharedPreferences("israr_device_auth_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `device registration supports 10 plus linked devices with independent permissions`() {
        val adminAuth = DeviceRegistrationManager.registerPrimaryDevice(
            context = context,
            phone = "03001234567",
            ownerName = "Israr",
            businessName = "IPKbizpro Main",
            workspaceId = "ws_ten_plus"
        )
        assertTrue(adminAuth.isPrimaryAdmin)

        // Add 12 secondary counter devices
        val now = System.currentTimeMillis()
        for (i in 1..12) {
            DeviceRegistrationManager.addLinkedDevice(
                context = context,
                device = LinkedDeviceInfo(
                    deviceId = "dev_counter_$i",
                    deviceName = "Counter #$i",
                    deviceRole = DeviceAuthInfo.ROLE_SECONDARY,
                    phoneNumber = "030000000${i.toString().padStart(2, '0')}",
                    linkedAt = now + i,
                    lastActive = now + i,
                    permissionMode = if (i % 2 == 0) {
                        DeviceAuthInfo.PERMISSION_READ_ONLY
                    } else {
                        DeviceAuthInfo.PERMISSION_READ_WRITE
                    }
                )
            )
        }

        val allDevices = DeviceRegistrationManager.getLinkedDevices(context)
        assertEquals(13, allDevices.size) // 1 primary + 12 counters
        assertTrue(allDevices.any { it.deviceId == adminAuth.deviceId })
        assertTrue(allDevices.any { it.deviceId == "dev_counter_12" })

        // Update permission for device 12 independently
        DeviceRegistrationManager.updateLinkedDevicePermission(
            context = context,
            deviceId = "dev_counter_12",
            permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE
        )
        val afterUpdate = DeviceRegistrationManager.getLinkedDevices(context)
        assertEquals(
            DeviceAuthInfo.PERMISSION_READ_WRITE,
            afterUpdate.first { it.deviceId == "dev_counter_12" }.permissionMode
        )
        assertEquals(
            DeviceAuthInfo.PERMISSION_READ_ONLY,
            afterUpdate.first { it.deviceId == "dev_counter_2" }.permissionMode
        )
        assertEquals(
            DeviceAuthInfo.PERMISSION_ADMIN,
            afterUpdate.first { it.deviceId == adminAuth.deviceId }.permissionMode
        )
    }

    @Test
    fun `wifi pairing barcode payloads round trip cleanly for both directions`() {
        val invite = WifiPairingManager.MainLanInvite(
            ip = "192.168.43.1",
            port = 51234,
            pin = "482910",
            permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE,
            workspaceId = "ws_alpha_01",
            businessName = "Noor Crockery",
            ownerName = "Israr",
            ownerPhone = "03001234567"
        )
        val mainPayload = WifiPairingManager.buildMainBarcodePayload(invite)
        assertTrue(mainPayload.startsWith(WifiPairingManager.PREFIX_MAIN_LAN))

        val parsedMain = WifiPairingManager.parseMainBarcodePayload(mainPayload)
        assertNotNull(parsedMain)
        assertEquals("192.168.43.1", parsedMain!!.ip)
        assertEquals(51234, parsedMain.port)
        assertEquals("482910", parsedMain.pin)
        assertEquals(DeviceAuthInfo.PERMISSION_READ_WRITE, parsedMain.permissionMode)
        assertEquals("ws_alpha_01", parsedMain.workspaceId)
        assertEquals("Noor Crockery", parsedMain.businessName)

        // New device switched to Barcode (LAN IP available)
        val newDevLan = WifiPairingManager.buildNewDeviceBarcodePayload(
            ip = "192.168.1.55",
            port = 49152,
            pin = "774411",
            deviceName = "Counter 4"
        )
        assertTrue(newDevLan.startsWith(WifiPairingManager.PREFIX_NEW_DEV_LAN))
        val parsedNewLan = WifiPairingManager.parseNewDeviceBarcodePayload(newDevLan)
        assertNotNull(parsedNewLan)
        assertEquals("192.168.1.55", parsedNewLan!!.ip)
        assertEquals(49152, parsedNewLan.port)
        assertEquals("774411", parsedNewLan.pin)
        assertEquals("Counter 4", parsedNewLan.deviceName)

        // Offline / Mobile Data fallback when LAN IP is unavailable
        val newDevOffline = WifiPairingManager.buildNewDeviceBarcodePayload(
            ip = null,
            port = 0,
            pin = "991122",
            deviceName = "Field Van"
        )
        assertTrue(newDevOffline.startsWith(WifiPairingManager.PREFIX_NEW_DEV_OFFLINE))
        val parsedOffline = WifiPairingManager.parseNewDeviceBarcodePayload(newDevOffline)
        assertNotNull(parsedOffline)
        assertEquals("", parsedOffline!!.ip)
        assertEquals(0, parsedOffline.port)
        assertEquals("991122", parsedOffline.pin)
        assertEquals("Field Van", parsedOffline.deviceName)
    }

    @Test
    fun `notification deep link routes all alert categories accurately`() {
        val stockIntent = NotificationDeepLink.buildLaunchIntent(
            context,
            NotificationRouteTarget(tab = VyaparTab.STOCK, stockLowOnly = true)
        )
        val stockTarget = NotificationDeepLink.fromIntent(stockIntent)
        assertNotNull(stockTarget)
        assertEquals(VyaparTab.STOCK, stockTarget!!.tab)
        assertTrue(stockTarget.stockLowOnly)

        val syncIntent = NotificationDeepLink.buildLaunchIntent(
            context,
            NotificationRouteTarget(tab = VyaparTab.SYNC_BACKUP)
        )
        val syncTarget = NotificationDeepLink.fromIntent(syncIntent)
        assertEquals(VyaparTab.SYNC_BACKUP, syncTarget!!.tab)
        assertFalse(syncTarget.stockLowOnly)

        val khataCustomerIntent = NotificationDeepLink.buildLaunchIntent(
            context,
            NotificationRouteTarget(tab = VyaparTab.KHATA, khataPartyTypeIndex = 0)
        )
        val khataCustomerTarget = NotificationDeepLink.fromIntent(khataCustomerIntent)
        assertEquals(VyaparTab.KHATA, khataCustomerTarget!!.tab)
        assertEquals(0, khataCustomerTarget.khataPartyTypeIndex)

        val khataSupplierIntent = NotificationDeepLink.buildLaunchIntent(
            context,
            NotificationRouteTarget(tab = VyaparTab.KHATA, khataPartyTypeIndex = 1)
        )
        val khataSupplierTarget = NotificationDeepLink.fromIntent(khataSupplierIntent)
        assertEquals(VyaparTab.KHATA, khataSupplierTarget!!.tab)
        assertEquals(1, khataSupplierTarget.khataPartyTypeIndex)

        val diaryIntent = NotificationDeepLink.buildLaunchIntent(
            context,
            NotificationRouteTarget(tab = VyaparTab.DIARY, diaryEntryId = 42L)
        )
        val diaryTarget = NotificationDeepLink.fromIntent(diaryIntent)
        assertEquals(VyaparTab.DIARY, diaryTarget!!.tab)
        assertEquals(42L, diaryTarget.diaryEntryId)

        assertNull(NotificationDeepLink.parseRoute("", null, false, 0L))
        assertNull(NotificationDeepLink.parseRoute("UNKNOWN_TAB", CustomerParty.PARTY_TYPE_CUSTOMER, false, 0L))
    }

    @Test
    fun `switchableBusinessesForDevice hides main account profiles on linked device unless device added its own`() {
        val mainBiz = BusinessProfile(
            id = 1L,
            name = "Main Store",
            createdByDeviceId = "dev_primary_1"
        )
        val mainSecondBiz = BusinessProfile(
            id = 2L,
            name = "Main Warehouse",
            createdByDeviceId = "dev_primary_1"
        )
        val ownCreatedBiz = BusinessProfile(
            id = 3L,
            name = "Counter 2 Kiosk",
            createdByDeviceId = "dev_counter_2"
        )
        val deletedOwnBiz = BusinessProfile(
            id = 4L,
            name = "Closed Kiosk",
            createdByDeviceId = "dev_counter_2",
            isDeleted = true
        )

        val mainAuth = DeviceAuthInfo(
            isRegistered = true,
            deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
            permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
            deviceId = "dev_primary_1",
            ownerName = "Israr"
        )
        val linkedAuth = DeviceAuthInfo(
            isRegistered = true,
            deviceRole = DeviceAuthInfo.ROLE_SECONDARY,
            permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE,
            deviceId = "dev_counter_2",
            deviceName = "Counter 2",
            ownerName = "Israr"
        )

        // Main Admin excludes another linked device's private businesses
        val mainSwitchable = switchableBusinessesForDevice(
            listOf(mainBiz, mainSecondBiz, ownCreatedBiz, deletedOwnBiz),
            mainAuth
        )
        assertEquals(listOf(1L, 2L), mainSwitchable.map { it.id })

        // Linked device with only Main Account businesses synced -> Switch Profile hidden (empty)
        val linkedWithoutOwn = switchableBusinessesForDevice(
            listOf(mainBiz, mainSecondBiz),
            linkedAuth
        )
        assertTrue(linkedWithoutOwn.isEmpty())

        // Linked device after adding its own new business -> sees own business plus shared Main Account businesses
        val linkedWithOwn = switchableBusinessesForDevice(
            listOf(mainBiz, mainSecondBiz, ownCreatedBiz, deletedOwnBiz),
            linkedAuth
        )
        assertEquals(listOf(3L, 1L, 2L), linkedWithOwn.map { it.id })

        assertEquals("🔗 Linked with Israr", formatLinkedDeviceBanner(linkedAuth))
        assertEquals(
            "🔗 Linked with Counter 2",
            formatLinkedDeviceBanner(linkedAuth.copy(ownerName = "Counter Staff"))
        )
    }
}
