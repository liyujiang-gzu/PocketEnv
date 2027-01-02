/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package cn.qqtheme.pocketenv.project.ui

import android.net.Uri
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.await
import cn.qqtheme.pocketenv.runtime.storage.DownloadsStore
import cn.qqtheme.pocketenv.runtime.storage.ExportedFile
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.BackupPaths
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/** 工作台未持久化备份弹窗：扫描排序、逐文件持久保存与二次确认删除。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectLocalBackupsTest {
    private val app = RuntimeEnvironment.getApplication()
    private lateinit var downloads: FakeDownloads
    private lateinit var bridge: StorageBridge
    private lateinit var viewModel: ProjectViewModel

    private class FakeDownloads : DownloadsStore {
        val exported = ArrayList<Triple<File, String, String>>()

        override fun export(
            source: File,
            relativePath: String,
            mime: String,
        ): Uri? {
            exported.add(Triple(source, relativePath, mime))
            return Uri.parse("content://downloads/${source.name}")
        }

        override fun list(
            relativePath: String,
            namePrefix: String,
            suffix: String,
        ): List<ExportedFile> = emptyList()

        override fun open(uri: Uri): InputStream = ByteArrayInputStream(ByteArray(0))

        override fun delete(uri: Uri): Boolean = true
    }

    @Before
    fun setUp() {
        SnackbarManager.clearQueue()
        downloads = FakeDownloads()
        bridge = StorageBridge(app, downloads)
        BackupPaths.localDir(bridge.guestRoot).deleteRecursively()
        bridge.prepareGuestDirs()
        viewModel = ProjectViewModel(app).apply { storage = bridge }
    }

    @After
    fun tearDown() {
        BackupPaths.localDir(bridge.guestRoot).deleteRecursively()
    }

    private fun createBackup(
        name: String,
        content: String,
        hash: String?,
    ): File {
        val dir = BackupPaths.localDir(bridge.guestRoot)
        val file = File(dir, name).apply { writeText(content) }
        if (hash != null) File(dir, "$name.sha256").writeText("$hash  $name\n")
        return file
    }

    @Test
    fun `进入工作台时检测到未持久化备份并弹出按时间降序列表`() {
        createBackup("ubuntu-delta-20260101-120000.tar.gz", "old", "hash-old")
        createBackup("ubuntu-delta-20260102-120000.tar.gz", "newer", null)
        val rootfs = createBackup("rootfs.tar.gz", "rootfs", "hash-rootfs")
        rootfs.setLastModified(stamp(2026, 1, 3))
        val project = createBackup("demo-20260104-120000.zip", "project", null)
        project.setLastModified(stamp(2026, 1, 4))

        viewModel.checkUnpersistedBackups()

        await { viewModel.ui.dialog is DialogState.LocalBackups }
        val dialog = viewModel.ui.dialog as DialogState.LocalBackups
        assertEquals(
            listOf(
                "demo-20260104-120000.zip",
                "rootfs.tar.gz",
                "ubuntu-delta-20260102-120000.tar.gz",
                "ubuntu-delta-20260101-120000.tar.gz",
            ),
            dialog.items.map { it.name },
        )
        assertEquals(
            listOf(
                app.getString(R.string.project_local_backup_kind_project),
                app.getString(R.string.project_local_backup_kind_rootfs),
                app.getString(R.string.project_local_backup_kind_ubuntu),
                app.getString(R.string.project_local_backup_kind_ubuntu),
            ),
            dialog.items.map { it.category },
        )
        assertTrue("缺失校验文件应显示占位符", dialog.items[0].hash.contains("—"))
        assertTrue("应展示时间", dialog.items[2].time.contains("2026-01-02 12:00:00"))
        assertTrue("应展示大小", dialog.items[2].size.contains("5 B"))
        assertTrue("应展示 hash", dialog.items[3].hash.contains("hash-old"))
        assertEquals(app.getString(R.string.project_local_backup_save), dialog.saveLabel)
        assertEquals(app.getString(R.string.project_local_backup_delete), dialog.deleteLabel)
        assertEquals(app.getString(R.string.project_local_backup_later), dialog.dismissLabel)
    }

    private fun stamp(
        year: Int,
        month: Int,
        day: Int,
    ): Long =
        java.time.LocalDateTime
            .of(year, month, day, 12, 0, 0)
            .atZone(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @Test
    fun `无本地备份时进入工作台不弹窗`() {
        viewModel.checkUnpersistedBackups()

        await { !viewModel.backupCheckRunning }
        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `持久保存导出公共目录并移除条目`() {
        val name = "ubuntu-delta-20260101-120000.tar.gz"
        val archive = createBackup(name, "backup", "hash-1")
        viewModel.checkUnpersistedBackups()
        await { viewModel.ui.dialog is DialogState.LocalBackups }

        viewModel.onDialogEvent(DialogEvent.LocalBackupSaveClicked(name))

        await { !archive.exists() && viewModel.ui.dialog == null }
        assertEquals(
            setOf(name, "$name.sha256"),
            downloads.exported.map { it.first.name }.toSet(),
        )
        assertTrue(downloads.exported.all { it.second == StorageBridge.BACKUP_RELATIVE_PATH })
        assertTrue(
            SnackbarManager.lastMessage
                ?.message
                .orEmpty()
                .contains(name),
        )
    }

    @Test
    fun `删除备份需二次确认且取消后返回列表`() {
        val name = "ubuntu-delta-20260101-120000.tar.gz"
        val archive = createBackup(name, "backup", "hash-1")
        viewModel.checkUnpersistedBackups()
        await { viewModel.ui.dialog is DialogState.LocalBackups }

        viewModel.onDialogEvent(DialogEvent.LocalBackupDeleteClicked(name))

        val confirm = viewModel.ui.dialog as DialogState.Confirm
        assertTrue("删除备份应使用危险色确认", confirm.danger)
        assertTrue(confirm.message.contains(name))
        assertTrue("确认前不应删除文件", archive.exists())

        viewModel.onDialogEvent(DialogEvent.Dismiss)
        assertTrue("取消删除应回到备份列表", viewModel.ui.dialog is DialogState.LocalBackups)
        assertTrue(archive.exists())
    }

    @Test
    fun `确认删除后删除归档与校验并关闭弹窗`() {
        val name = "ubuntu-delta-20260101-120000.tar.gz"
        val archive = createBackup(name, "backup", "hash-1")
        viewModel.checkUnpersistedBackups()
        await { viewModel.ui.dialog is DialogState.LocalBackups }
        viewModel.onDialogEvent(DialogEvent.LocalBackupDeleteClicked(name))

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            !archive.exists() &&
                viewModel.ui.dialog == null &&
                SnackbarManager.lastMessage
                    ?.message
                    .orEmpty()
                    .contains(name)
        }
        assertFalse(File(archive.parentFile, "$name.sha256").exists())
        assertTrue(
            SnackbarManager.lastMessage
                ?.message
                .orEmpty()
                .contains(name),
        )
    }
}
