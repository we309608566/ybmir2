# Resource inventory diagnostic

resources.Scan("/storage/emulated/0/mir2") walks the four fixed categories independently: data/, map/, wav/, and server/. It never falls back to another category and does not follow symlinks.

For .wil and .wix files it records the first four bytes as hexadecimal and printable ASCII. This is diagnostic evidence only: it does not claim that WILI, WIL, or any other signature has been parsed. The resulting relative paths and byte signatures can be compared with the fixed Delphi source and the actual ten-anniversary files on the phone before implementing a decoder.

The scanner deliberately does not decode full files or read large assets into memory.

`resources.ResolvePath(root, category, relativePath)` resolves a file only within the requested `data`, `map`, `wav`, or `server` category. It rejects unknown categories, absolute paths, and lexical `..` traversal; it does not fall back to another category or claim to validate the file's format.
