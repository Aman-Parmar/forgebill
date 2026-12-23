# Fonts

Bundled in `app/src/main/res/font` and `wear/src/main/res/font`, subset to
Latin + Latin Extended-A + currency/punctuation. No downloadable fonts.

| File | Family | Instance | Size |
|---|---|---|---|
| archivo_regular.ttf | Archivo | wght 400, wdth 100 | 52,756 B |
| archivo_bold.ttf | Archivo | wght 700, wdth 100 | 52,692 B |
| archivo_expanded_extrabold.ttf | Archivo | wght 800, wdth 112 | 52,788 B |
| plex_mono_medium.ttf | IBM Plex Mono | 500 | 50,596 B |

Total 208,832 B (~209KB) per module. Width/weight axes baked as instances
(variable file alone subsets to ~297KB, over the 250KB budget, and static
instances render identically on every device). Display = wdth 112, UI = 100.

Licenses: SIL Open Font License 1.1 — `Archivo-OFL.txt`, `IBMPlexMono-OFL.txt`
in this folder. In-app credit: Settings → About.
