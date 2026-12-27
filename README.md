```


```
# Spellbook
![266739606-95d4b797-1db6-4dfa-a60a-a3781518cff0](https://github.com/user-attachments/assets/9eca4fad-368c-4059-a5b7-a6e669e80a99)

### Setup
Patches are handled by [papercut](https://github.com/PaperMC/papercut), Gradle only compiles.

Until papercut is released, `paperweight`, `sculptor`, `mache` and `Paper` have to be cloned next to this folder, see `papercut.json`.
On Windows this also needs a patched codebook (`codebook`, branch `windows-classpath`) published to mavenLocal.

On Windows, use PowerShell and run these once first:
```powershell
.\papercutw.bat apply single-files
.\gradlew.bat :help --no-configuration-cache
```

- `papercutw apply`: set up the sources and apply all patches. Discards everything that is not rebuilt.
- `papercutw fixup sources`: put edits to Minecraft files into the file patches
- `papercutw rebuild`: turn commits back into patches
- `gradlew createPaperclipJar`: build the server

### Updating Paper
1. Set `updatingFrom` in `papercut.json` to the full hash of the last Papyrus commit
2. Update the upstream (the `Paper` clone, later the `commit` in `papercut.json`)
3. Run `papercutw apply-or-move sources paper-server paper-api`, patches that fail end up in a `rejected` folder
4. Fix them by hand, then `fixup` and `rebuild`
5. Run `papercutw apply`, remove `updatingFrom`, and build
