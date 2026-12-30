// MyGoMusicTVApp.swift
// MyGo Music Apple tvOS 原生客户端入口

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
#if canImport(MyGoMusicTVUI)
import MyGoMusicTVUI
#endif
import SwiftUI

@main
struct MyGoMusicTVApp: App {
    @StateObject private var appModel = AppModel(deferHeavyStartup: true)

    var body: some Scene {
        WindowGroup {
            TVMainRootView()
                .environmentObject(appModel)
        }
    }
}
