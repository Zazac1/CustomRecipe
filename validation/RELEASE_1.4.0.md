# 1.4.0+Universal verification

- **PASS:** 99 included language files, each with all 294 keys, no empty values or English-copy locales, valid locale tags, and matching format arguments.
- **PASS:** shared key sets and format arguments compared with all 17 current mod source variants.
- **PASS:** ZIP root, entries and file bytes match the source pack; only assets/, pack.mcmeta and pack.png are shipped.
- **PASS in-game:** Fabric 1.20.1 in Italian and Fabric 26.3 in German resolved the expected translation strings from this exact release ZIP. Each rendered and captured eighteen editor screens at 1920 x 1080.
- **Limits:** these representative client tests do not certify every language's wording or gameplay on every loader. Newly completed translations are machine-assisted.
- **Known legacy limitation:** the universal pack may show a newer-pack warning in old Minecraft clients. This is documented in the release notes.
- **Modrinth:** ZIP and metadata are ready for Gamera75; the current account cannot upload or edit versions.

SHA-256: `392e1211fb6d3f116d8b9680731a056d2a361e751894a322099d36fb7c1d1841`.

See [current-pack-verification.json](current-pack-verification.json), [client-pack-tests-1.4.0.json](client-pack-tests-1.4.0.json), and [representative captures](client-evidence/).
