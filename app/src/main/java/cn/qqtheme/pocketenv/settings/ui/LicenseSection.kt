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
package cn.qqtheme.pocketenv.settings.ui

import android.content.Context
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.settings.ui.license.LicenseComponent
import cn.qqtheme.pocketenv.settings.ui.license.LicenseSource
import org.json.JSONArray
import java.io.IOException
import java.util.ArrayList
import java.util.Collections

/**
 * 许可数据与正文组装：第三方组件清单、组件详情正文、APP 自身许可正文。
 *
 * <p>设置页的许可详情以半屏底部弹窗承载（「源码许可协议」行在设置根页上弹出、第三方组件详情
 * 在许可列表页上弹出），长正文在此按需组装并从 assets 读取，避免把许可全文塞进 saved state。
 *
 * <p>本类只负责数据读取与缓存；可观察状态由 [cn.qqtheme.pocketenv.ui.compose.license.ThirdPartyViewModel] 持有。
 */
class LicenseSection(
    private val context: Context,
) : LicenseSource {
    private var components: List<LicenseComponent>? = null
    private var loadError: String? = null

    /** 组件清单；首次访问时从 assets 加载并缓存，解析失败返回空列表（原因见 [loadError]）。 */
    override fun components(): List<LicenseComponent> {
        ensureLoaded()
        return components!!
    }

    /** 清单解析失败的提示；null 表示加载成功。 */
    override fun loadError(): String? {
        ensureLoaded()
        return loadError
    }

    /** APP 自身许可页标题。 */
    fun appLicenseTitle(): String = context.getString(R.string.title_app_license)

    /** APP 自身许可正文：随包的 MulanPSL-2.0 全文。 */
    fun appLicenseBody(): String = readAssetOr(APP_LICENSE_ASSET, R.string.settings_app_license_load_failed)

    /** 组件详情正文：许可 + 版本 + 主页 + 完整协议全文（若有）。 */
    fun componentBody(name: String): String {
        val component = find(name)
        if (component == null) return context.getString(R.string.third_party_unknown_license)
        val body = StringBuilder()
        body.append(context.getString(R.string.third_party_license_label)).append(component.license)
        if (component.version != null) {
            body.append(context.getString(R.string.third_party_version_line)).append(component.version)
        }
        if (component.homepage != null) {
            body.append(context.getString(R.string.third_party_homepage_line)).append(component.homepage)
        }
        if (component.sourceUrl != null) {
            body.append(context.getString(R.string.third_party_source_line)).append(component.sourceUrl)
        }
        body.append('\n')

        if (component.licenseFile != null) {
            body.append(context.getString(R.string.third_party_fulltext_header))
            body.append(readAssetOr(component.licenseFile, R.string.third_party_read_failed))
        } else if (component.license.startsWith("UNKNOWN")) {
            body.append(context.getString(R.string.third_party_unknown_license))
        } else if (component.homepage != null) {
            body.append(context.getString(R.string.third_party_see_homepage))
        }
        return body.toString()
    }

    /** 从 assets 读取组件清单并缓存；解析失败时记录错误，由列表空态展示。 */
    private fun ensureLoaded() {
        if (components != null) return
        components =
            try {
                parseComponents()
            } catch (error: Exception) {
                loadError = context.getString(R.string.third_party_load_failed, error.message)
                Collections.emptyList()
            }
    }

    @Throws(Exception::class)
    private fun parseComponents(): List<LicenseComponent> {
        val out = ArrayList<LicenseComponent>()
        val array = JSONArray(readAsset(MANIFEST_ASSET))
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val name = o.optString("name", "")
            if (name.isEmpty()) continue
            out.add(
                LicenseComponent(
                    name,
                    if (o.isNull("version")) null else o.optString("version", null),
                    o.optString("license", "UNKNOWN"),
                    if (o.isNull("homepage")) null else o.optString("homepage", null),
                    if (o.isNull("licenseFile")) null else o.optString("licenseFile", null),
                    if (o.isNull("sourceUrl")) null else o.optString("sourceUrl", null),
                ),
            )
        }
        return out
    }

    private fun find(name: String): LicenseComponent? {
        for (component in components()) {
            if (component.name == name) return component
        }
        return null
    }

    /** 读取 asset 全文；失败时返回带错误信息的提示文本。 */
    private fun readAssetOr(
        path: String,
        errorRes: Int,
    ): String =
        try {
            readAsset(path)
        } catch (error: Exception) {
            context.getString(errorRes, error.message)
        }

    /** 读取 asset 全文，IO 异常交由调用方分类处理。 */
    @Throws(IOException::class)
    private fun readAsset(path: String): String {
        val text = StringBuilder()
        context.assets.open(path).bufferedReader().use { reader ->
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                text.append(line).append('\n')
            }
        }
        return text.toString()
    }

    companion object {
        private const val MANIFEST_ASSET = "licenses/licenses.json"

        /** APP 自身许可全文随包 asset（由仓库根 LICENSE 拷贝，单测校验一致性）。 */
        private const val APP_LICENSE_ASSET = "licenses/MulanPSL-2.0.txt"
    }
}
