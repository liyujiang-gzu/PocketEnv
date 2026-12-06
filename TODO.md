# 待办

- [ ] 移植 main(2ac235a) 7 笔新功能到 Kotlin 版
  - [ ] cherry-pick 纯构建/非迁文件提交：803053c(fix/install)、fd67bc5(gradle)、2ac235a(licenses)
  - [ ] fa491c4 连接器勾选智能体：Toolbox.kt / SettingsActivity.kt / DialogState.kt(冲突)
  - [ ] 8a28a4a 工具卡与技能包内联安装/卸载：SkillPacks.kt / SettingsActivity.kt / TestTags.kt
  - [ ] 1aa063c 技能包卸载残留修复：SkillPacks.kt
  - [ ] 5abc4ea gen-image 模型列表：SettingsActivity.kt / GenImageConfig.kt / 新增 GenImageModels.kt / DialogState.kt
  - [ ] 新增测试搬迁：GenImageModelsTest / SettingsMcpAgentsTest / ToolboxTest / SkillPacksTest / ComponentsTest 等
- [ ] 全量 lint + spotless + 单测，合入前自检
