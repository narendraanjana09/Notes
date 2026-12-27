import Foundation

/// The files that make up someone's notes. Both apps keep the same ones, so they are passed on as they are;
/// on the way they are called what Android's transfer calls them.
enum NoteFiles {
    /// Version of NotesDatabase; the same number is in Android's data_extraction_rules.xml.
    static let version = 3

    typealias File = (url: URL, path: String)
    enum Problem: Error { case newerVersion, noNotes }

    private static let images = "app/files/images/"
    private static let places: [(name: String, path: String)] = [
        ("notes_v2.db", "app/databases/notes_v2.db"),
        ("notes_v2.db-wal", "app/databases/notes_v2.db-wal"),
        ("notes.preferences_pb", "app/files/notes.preferences_pb"),
    ]

    /// Every file there is to hand over in the app's documents folder.
    static func inside(_ docs: URL) -> [File] {
        let folder = docs.appendingPathComponent("images")
        let pictures = (try? FileManager.default.contentsOfDirectory(atPath: folder.path)) ?? []
        let all: [File] = places.map { (docs.appendingPathComponent($0.name), $0.path) }
            + pictures.map { (folder.appendingPathComponent($0), images + $0) }
        return all.filter { FileManager.default.fileExists(atPath: $0.url.path) }
    }

    /// Puts the files that arrived in [url] where the app expects them.
    static func bring(from url: URL, version source: String, into docs: URL, progress: Progress) throws {
        // Notes from a newer version of the app couldn't be opened here.
        guard (Int(source) ?? 0) <= version else { throw Problem.newerVersion }
        let fm = FileManager.default
        guard fm.fileExists(atPath: url.appendingPathComponent(places[0].path).path) else { throw Problem.noNotes }

        let folder = docs.appendingPathComponent("images")
        try fm.createDirectory(at: folder, withIntermediateDirectories: true)
        let pictures = (try? fm.contentsOfDirectory(atPath: url.appendingPathComponent(images).path)) ?? []
        let all = places.map { (from: $0.path, to: docs.appendingPathComponent($0.name)) }
            + pictures.map { (from: images + $0, to: folder.appendingPathComponent($0)) }

        progress.totalUnitCount = Int64(all.count)
        for file in all {
            try Task.checkCancellation()
            let from = url.appendingPathComponent(file.from)
            if fm.fileExists(atPath: from.path) {
                if fm.fileExists(atPath: file.to.path) { try fm.removeItem(at: file.to) }
                try fm.copyItem(at: from, to: file.to)
            }
            progress.completedUnitCount += 1
        }
    }
}
