# Quellen und Rechte

Alle Sprüche und Figuren sind eigene. Husten und Ausatmen rechnet `stimmen.py` selbst, es gibt keine fremden Klänge.

Die Stimmen kommen von [Piper](https://github.com/OHF-voice/piper1-gpl) mit fertigen Sprechern aus
[rhasspy/piper-voices](https://huggingface.co/rhasspy/piper-voices/tree/main/de/de_DE), geprüft in der jeweiligen
`MODEL_CARD` am 31.12.2026:

| Figur | Sprecher | Lizenz der Aufnahmen | Grundmodell laut Karte |
|---|---|---|---|
| Gerold, Albrecht | `thorsten` medium | CC0, [Thorsten-Voice](https://github.com/thorstenMueller/Thorsten-Voice) | `rdh` (nl_BE), CC0 |
| Hinnerk | `thorsten_emotional` medium, Sprecher `sleepy` | CC0, Thorsten-Voice | `thorsten` medium, CC0 |
| Rosel | `kerstin` medium | CC0, [voice-datasets](https://github.com/OHF-Voice/voice-datasets) | `hifi_tts_92`, Aufnahmen CC BY 4.0, siehe unten |

Das Grundmodell von `kerstin` ist mit Sprecherin 92 (Cori Samuel, LibriVox) aus dem
[Hi-Fi Multi-Speaker English TTS Dataset](https://www.openslr.org/109/) trainiert: Bakhturina, Lavrukhin, Ginsburg und
Zhang, 2021, [arXiv:2104.01497](https://arxiv.org/abs/2104.01497), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
Damit ist die Quelle genannt, wie es diese Lizenz verlangt. Im Paket sind keine Aufnahmen daraus, die Stimme ist mit
`kerstin` (CC0) fertig trainiert. Eine eigene Karte für `hifi_tts_92` gibt es bei den Sprechern nicht.

Nicht genommen: `pavoque` (nur nicht kommerziell), `eva_k`, `karlsson`, `ramona` (Lizenz nicht genannt), `mls`
(CC BY 4.0, aber unverständlich), `thorsten` low und high (Herkunft des Grundmodells unklar).

Die Modelle liegen nicht im Repo. Piper selbst steht unter GPL 3, das betrifft das Werkzeug, nicht die Klänge.
