import AppMigrationKit
import ExtensionFoundation
import Foundation

/// Hands the notes over when someone moves between an iPhone and an Android phone. Between two iPhones iOS copies them by itself.
@main
final class AppMigrationHandler: AppMigrationExtension {
    let resourcesImportProgress = Progress(totalUnitCount: 1)

    private var files: [NoteFiles.File] { NoteFiles.inside(appContainer.documentsDirectory) }
}

extension AppMigrationHandler: ResourcesExporting {
    func exportResources(to archiver: ResourcesArchiver, request: MigrationRequest) async throws {
        for file in files { try await archiver.appendItem(at: file.url, pathInArchive: file.path) }
    }

    var resourcesSizeEstimate: Int {
        files.reduce(0) { $0 + ((try? $1.url.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0) }
    }

    var resourcesVersion: String { String(NoteFiles.version) }

    /// Mostly pictures, which are compressed already.
    var resourcesCompressible: Bool { false }
}

extension AppMigrationHandler: ResourcesImporting {
    func importResources(at url: URL, request: ResourcesImportRequest) async throws {
        try NoteFiles.bring(from: url, version: request.sourceVersion, into: appContainer.documentsDirectory, progress: resourcesImportProgress)
    }
}
