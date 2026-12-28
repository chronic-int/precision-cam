# P1.9 — Relatório técnico do redesign e investigação JPEG

Data: 2026-10-20. Branch exclusiva: `p1/codex-camera-runtime`.
Entrega para revisão independente; não constitui aceitação da P1 ou autorização de distribuição.

## Identidades verificadas

| Referência | SHA |
| --- | --- |
| Baseline Codex | `3c45749b18e0d0b6ba110bea243182f7f58407ae` |
| Investigação/contratos JPEG | `3b915897489f999afa7f7d1e6adf07fb72246e6d` |
| Interface/feedback/versão | `25fd7009c54c6d9808acaab85f046395d5321b1e` |
| Código e testes finais desta entrega | `e33f123d1c651594b347edcc2b7d3d23e16fb5a9` |
| Blueprint Antigravity consultado por Git | `02db3b94f653872d788b1436a56d247d10815b0c` |
| main e integration/p0, confirmados antes e depois da implementação | `5030c2648eedda8e81121e0ebd9c9cfcb7878990` |

O commit que contém este relatório é documental, posterior ao código testado;
obter o SHA com `git log -1 --format=%H -- docs/coordination/P1_PREMIUM_REDESIGN_REPORT.md`.
O SHA documental não identifica outro APK ou uma nova execução de testes. Os
ficheiros de implementação/teste/build são idênticos aos do commit de código acima.

Foi reutilizado o worktree isolado existente. Não se criou outra branch, não se fez
merge/reset/force-push nem se alteraram o destino oficial, a branch do Antigravity,
a visibilidade privada ou o default branch. Não foram editados `docs/ux/`,
`docs/modes/`, `docs/qa/` ou `distribution/site/`. Roadmap e todos os 13 modos
preservados. Sem Video, RAW, motor neural, publicação de APK/Release/Pages ou
credenciais de release. O telefone remoto não foi operado nesta entrega.

Identidade APK: `com.precisioncam.app`, `0.1.9-p1-dev`, versionCode **3**, minSdk **23**,
target/compile **37**. Gradle 9.6.1, AGP 9.3.1, Kotlin 2.4.21, CameraX 1.6.2,
ExifInterface 1.4.2 e ferramentas APK 36.0.0 preservados; sem novas dependências.

## Alterações e achados corrigidos

| Área / ficheiros | Resultado |
| --- | --- |
| core/.../camera/PhotographicQuality.kt e testes | Política limitada de resolução, aritmética Long, foco reportado sem promessa de nitidez e cálculo de atraso condicionado à fonte de timestamps |
| core/.../media/JpegPayload.kt e testes | Comparação interna do JPEG codificado, sem exportar hash identificável da imagem |
| core/.../camera/CameraStateTest.kt | Regressão: a recuperação do preview conserva o resultado falhado da fotografia até à próxima admissão |
| app/.../camera/AndroidCapabilityProbe.kt, CameraCoordinator.kt, CaptureMeasurements.kt | Preferência JPEG normal até 12,5 MP; dimensões negociadas/adquiridas/finais, ISO/exposição, AF/AE e tempos relativos, com correspondência exacta de geração/timestamp |
| app/.../media/PhotoRepository.kt | Preservação de metadados fotográficos e verificação contra recompressão na escrita EXIF; original conservado se houver alteração do conteúdo codificado |
| MainActivity.kt e ui/*.kt | Componentes Obsidian separados; cabeçalho compacto, preview dominante, obturador/ícones, zoom/pinch, retícula/EV, grelha, recuperação e painel adaptativo |
| media/PhotoThumbnail.kt | Miniatura verdadeira, descodificação limitada em IO, oito orientações/reflexões EXIF; sem modificar o JPEG |
| feedback/FeedbackReport.kt | Relatório local revisto antes de Sharesheet; allowlist, métricas opt-in, sem anexos/identificadores/logs privados automáticos |
| app/build.gradle.kts, strings.xml, tools/apk_bundle.py e testes | Versão de desenvolvimento explícita; candidato controlado exige versionCode acima de 3; mensagens de foco rigorosas |
| CameraRuntimeTest.kt, PhotoRepositoryTest.kt, CameraPremiumUiTest.kt, FeedbackReportTest.kt | Aquisição/qualidade observável, detalhe sintético para testes de armazenamento, protecção de retenções preexistentes, UI nativa e privacidade |
| tools/android_permission_smoke.py | Screenshots exigem opt-in explícito `--capture-permission-ui`; CI normal não os recolhe |
| README, P1_ANDROID_RUNTIME.md e quatro documentos P1.9 | Arquitectura, protocolo físico, evidência, compatibilidade e limites |

A resolução-alvo anterior de 1920×1440 podia limitar detalhe; não se afirma que
todos os aparelhos tivessem usado exactamente esse tamanho. Agora prefere-se o
maior tamanho normal 4:3 anunciado até 12,5 MP, mantendo CameraX como negociador.
JPEG 95 e MINIMIZE_LATENCY foram conservados para não mudar vários parâmetros
fotográficos simultaneamente. O ganho real e o custo de memória/latência ainda
precisam de medição física.

Correcções adicionais descobertas na validação: PreviewView inicialmente ausente
da árvore acessível; rótulos/acções de grelha e opt-in desligados; progressos de
sliders sem associação explícita ao nome; aviso de fotografia falhada apagado
visualmente pela recuperação do preview; timestamps inválidos admitidos na fila de
observações; atalhos secundários abaixo da dobra em paisagem. Os testes nativos
agora seguem também o nó de acção que contém o texto de botões Material e aguardam
as transições reais do painel, em vez de assumir conclusão imediata da animação.

O blueprint e os desvios deliberados estão na
[arquitectura UI](../architecture/P1_PREMIUM_UI_IMPLEMENTATION.md). Sem locks,
ópticas, timer, proporções ou processamento fictícios. Não se mudou a lógica de
publicação para acomodar o desenho.

## Validação efectivamente executada

Código testado: `e33f123d1c651594b347edcc2b7d3d23e16fb5a9`. Todas as alterações
locais posteriores são documentação/evidência; nenhuma alteração a app/core/tools
ocorreu durante estas execuções finais.

```powershell
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug --rerun-tasks --no-daemon --console=plain --max-workers=2
python -m unittest discover -s tools -p "test_*.py"
actionlint -shellcheck= .github/workflows/p0-verification.yml
adb -s emulator-5580 shell am instrument -w -r com.precisioncam.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5582 shell am instrument -w -r -e class com.precisioncam.app.PhotoRepositoryTest,com.precisioncam.app.FeedbackReportTest com.precisioncam.app.test/androidx.test.runner.AndroidJUnitRunner
```

As chamadas ADB foram precedidas de instalação app/test APK e selecção explícita
de emuladores próprios. Em API 28, READ/WRITE foram revogadas antes dos testes para
exercitar retenção com permissão negada/parcial e publicação após concessão.

| Verificação | Resultado final local |
| --- | --- |
| JVM | **PASS**: 134 testes, 0 falhas/erros/skips, execução nova |
| Python APK | **PASS**: 23 testes, incluindo rejeição de candidato controlado com código 3 |
| Configuração/debug APK/test APK/Lint | **PASS**: 85 tarefas efectivamente executadas, 3m10s, `--rerun-tasks`; Lint sem issues |
| Workflows | **PASS** actionlint; triggers, gates privados e versões fixadas preservados; ShellCheck **NOT RUN**, indisponível |
| API 29 Windows/WHPX, duas câmaras environment | **PASS**: 11 aprovados, 0 falhas, 1 excluído por ser específico de API <=28; 51,88s |
| API 28 Windows/WHPX, armazenamento/feedback | **PASS**: 8 aprovados, 0 falhas, 2 excluídos por exigirem MediaStore API >=29; 2,877s. Fixtures de armazenamento são sintéticas |
| UI nativa API 29 | **PASS**: retrato/paisagem, alvos dentro da janela >=48 dp, grelha, feedback sem envio, EV máximo confirmado pelo CameraX e reposição a 0 |
| Manifest/signing/alignment local | **PASS**: identidade/permissões/minSdk conferidos por aapt2; apksigner verifica v1/v2 para minSdk23; zipalign `-c -P 16 4` aprovado |
| Novo teste físico / benchmark nativo | **NOT RUN**: telefone longe/em uso remoto; execução posterior pelo proprietário |
| Compatibilidade física API 23–28 | **NOT RUN / UNVERIFIED** |
| Distribuição controlada persistente | **BLOCKED**: certificado aprovado/segredos e autorização do proprietário necessários |

[Dados locais sanitizados](evidence/p19-emulator/validation-local.json) incluem
nomes/estados dos testes e geometria, sem IDs de dispositivo, caminhos privados ou
fotografias. APK local `app/build/outputs/apk/debug/app-debug.apk`:
SHA-256 `6cc846c92c94371eccd5b6512efebd485f00b591ad6d8297715080c2423f1126`.
Certificado debug local SHA-256
`80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`.
A verificação não transforma a chave debug em certificado de release; v3/v4 e
SourceStamp não são usados. O apksigner emite 83 avisos de entradas META-INF não
protegidas pelo esquema v1; foram registados, sem suprimir a saída da ferramenta.
Não houve instalação no telefone desta versão.

### CI e artefacto privado

**PASS**, [run 39375770595](https://github.com/chronic-int/precision-cam/actions/runs/39375770595),
workflow_dispatch com `emulator_tests=true`, SHA
`e33f123d1c651594b347edcc2b7d3d23e16fb5a9`, tentativa 1. Jobs contracts e android
terminaram com sucesso. Confirmados: wrapper/configuração, 134 testes JVM, 23 testes
Python, build/debug APK/Lint, política de manifest/signing/alignment, oito verificações
de permissões/latch térmico/recuperação e 11 testes Android aprovados, 0 falhas e
1 caso legacy NOT RUN em API 29. O latch injectado em teste verifica a política de
segurança; não mede temperatura ou workload térmico físico.

[Artefacto APK privado 12243760823](https://github.com/chronic-int/precision-cam/actions/runs/39375770595/artifacts/12243760823):
`precision-cam-debug-e33f123d1c651594b347edcc2b7d3d23e16fb5a9-39375770595-1`.
Contém o APK abaixo, `SHA256SUMS` e `build-metadata.json`. Retenção configurada:
14 dias, acesso autenticado ao repositório privado; não é uma publicação pública.

```text
precision-cam-0.1.9-p1-dev-vc3-e33f123d1c651594b347edcc2b7d3d23e16fb5a9-debug.apk
APK SHA-256: e7752e9ed38a00c732fbe82a6a132a7f681960cd49044e09edf5754a6b313e1a
Certificado CI SHA-256: baa0c7b99e0ff28d587fbd03da947d8346ff2642980d1560212bcd81b428e556
```

O ZIP foi descarregado, o hash do APK comparado com os metadados e SHA256SUMS,
e a assinatura verificada novamente com apksigner local. Os metadados registam
`source_dirty=false`, o SHA exacto, aplicação/versão e `publication_approved=false`.
O certificado CI difere do debug local: não se assume actualização in-place sobre
o telefone nem estabilidade entre runners. Não se criaram credenciais persistentes.

Evidência privada adicional: runtime **12243752483**, Lint **12243434730**, contratos
**12242802888**. Os três JSON/textos do runtime incluem proveniência, oito checks e
12 casos; não há screenshots nesse artefacto. As imagens deste relatório foram
recolhidas manualmente apenas no emulador autorizado.
[Resumo CI sanitizado](evidence/p19-emulator/validation-ci.json) e
[metadados APK originais](evidence/p19-emulator/ci-apk-build-metadata.json) preservam
as identidades e digests. O commit documental posterior é ignorado pelos triggers
de paths; não é apresentado como uma nova execução CI ou outro APK.

### Histórico de falhas preservado

As primeiras tentativas API 29 Windows declararam zero câmaras ou apenas traseira
apesar de features de câmara declaradas. Com duas câmaras environment, houve ainda
timeouts JPEG e timestamps repetidos/não positivos. A execução final passou o
percurso CameraX, mas a causalidade e a intermitência permanecem **OPEN**. Não se
atribui automaticamente a falha ao emulador ou à aplicação e não se enfraqueceu a
verificação de capacidades. O finding API 28/HAL/System UI anterior também permanece
**OPEN**; os passes de armazenamento não o resolvem.

As primeiras passagens de compilação/Lint/UI expuseram recursos gerados em momentos
diferentes, locale, parâmetros de Modifier, acessibilidade e navegação do painel.
Foram corrigidos sem baselines/supressões para esconder problemas. Os passes
finais substituem essas tentativas como estado actual, sem as reclassificar como PASS.
Runs CI cancelados por supersessão ou com falha em revisões intermédias são
históricos, nunca provas do commit final.

## Evidência visual autorizada

O proprietário autorizou **apenas o emulador de teste**. As quatro imagens são
screenshots reais do app em API 29, código final, com o ambiente virtual fornecido
pelo emulador. Sem acesso ao telefone, fotografias privadas ou montagens geradas.
A miniatura representa um JPEG efectivamente adquirido dessa cena virtual.

- [Retrato](evidence/p19-emulator/portrait-api29.png): preview 975×1300 px, barra compacta, deck e miniatura.
- [Paisagem](evidence/p19-emulator/landscape-api29.png): preview 1188×891 px, coluna de captura e margens FIT_CENTER.
- [Definições em paisagem](evidence/p19-emulator/settings-landscape-api29.png): três atalhos secundários visíveis.
- [Resultado da medição](evidence/p19-emulator/metering-api29.png): mensagem sem promessa de nitidez ou anúncio de sucesso de AF.

Obturador medido: 200×200 px; definições/troca: 126×126 px, densidade 2,625,
mínimo testado 124 px (48 dp com tolerância de arredondamento). Não se possui uma
imagem de referência anterior autorizada para comparação pixel a pixel. As
alterações visuais são demonstradas pelas imagens novas e pelo diff dos componentes.
A cena virtual roda com a configuração do emulador; isso não valida nem invalida a
orientação física preview/JPEG de um telefone. Letras ampliadas, leitor de ecrã,
todas as janelas/OEMs e ergonomia física permanecem por validar.

## Riscos e handoff

| Prioridade | Estado / acção |
| --- | --- |
| HIGH | Nova medição física de resolução, AF/AE, nitidez, blur, exposição, frente/traseira, orientação e estabilidade: NOT RUN. Executar o protocolo de sete cenas |
| HIGH | Aceitação visual/ergonomia/acessibilidade no telefone pendentes; emulador não substitui hardware |
| HIGH | Câmara/HAL/System UI API 28: OPEN. Intermitência de captura API 29 Windows: OPEN apesar do passe final |
| MEDIUM | Flash não exposto no telefone anterior continua OPEN; sem nova prova de disparo |
| MEDIUM | Campo de visão/espelho entre preview e fotografia: não medido em hardware; FIT_CENTER não promete WYSIWYG universal |
| MEDIUM | Memória/latência/térmica com maior resolução, 16 KiB, disk-full, escrita interrompida e SAF externo precisam de testes adicionais |
| MEDIUM | Resultado Camera2 exacto pode faltar; campos permanecem UNKNOWN, sem herdar frame de preview |
| LOW | Régua radial, locks, timer, outras proporções, nível e mirror configurável ficam para revisão posterior, sem controlos fictícios |

Entregáveis: [investigação e protocolo](P1_IMAGE_QUALITY_INVESTIGATION.md),
[arquitectura UI](../architecture/P1_PREMIUM_UI_IMPLEMENTATION.md),
[compatibilidade antiga](P1_LEGACY_COMPATIBILITY_STATUS.md) e este relatório.
Antigravity deve rever o desenho implementado, os nomes reais das APIs, a distinção
entre AF reportado/nitidez e os limites declarados, sem tratar o emulador como
benchmark fotográfico.

**Recomendação:** pronto para nova revisão pelo proprietário e ChatGPT e para
execução do benchmark físico preparado. Não há evidência de superioridade
fotográfica, aceitação final da P1 ou aprovação de integração/distribuição. O
proprietário conserva decisões de prioridades, âmbito de release e publicação.

## Inventário de ficheiros alterados desde a baseline

```text
README.md
app/build.gradle.kts
app/src/androidTest/kotlin/com/precisioncam/app/CameraPremiumUiTest.kt
app/src/androidTest/kotlin/com/precisioncam/app/CameraRuntimeTest.kt
app/src/androidTest/kotlin/com/precisioncam/app/FeedbackReportTest.kt
app/src/androidTest/kotlin/com/precisioncam/app/PhotoRepositoryTest.kt
app/src/main/kotlin/com/precisioncam/app/MainActivity.kt
app/src/main/kotlin/com/precisioncam/app/camera/AndroidCapabilityProbe.kt
app/src/main/kotlin/com/precisioncam/app/camera/CameraCoordinator.kt
app/src/main/kotlin/com/precisioncam/app/camera/CaptureMeasurements.kt
app/src/main/kotlin/com/precisioncam/app/feedback/FeedbackReport.kt
app/src/main/kotlin/com/precisioncam/app/media/PhotoRepository.kt
app/src/main/kotlin/com/precisioncam/app/media/PhotoThumbnail.kt
app/src/main/kotlin/com/precisioncam/app/ui/CameraControls.kt
app/src/main/kotlin/com/precisioncam/app/ui/CameraSafetyPanels.kt
app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt
app/src/main/kotlin/com/precisioncam/app/ui/CameraViewfinder.kt
app/src/main/kotlin/com/precisioncam/app/ui/ObsidianTheme.kt
app/src/main/res/values/strings.xml
core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotographicQuality.kt
core/contracts/src/main/kotlin/com/precisioncam/core/media/JpegPayload.kt
core/contracts/src/test/kotlin/com/precisioncam/core/camera/CameraStateTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/camera/PhotographicQualityTest.kt
core/contracts/src/test/kotlin/com/precisioncam/core/media/JpegPayloadTest.kt
docs/architecture/P1_ANDROID_RUNTIME.md
docs/architecture/P1_PREMIUM_UI_IMPLEMENTATION.md
docs/coordination/P1_IMAGE_QUALITY_INVESTIGATION.md
docs/coordination/P1_LEGACY_COMPATIBILITY_STATUS.md
docs/coordination/P1_PREMIUM_REDESIGN_REPORT.md
docs/coordination/evidence/p19-emulator/capture-observation.json
docs/coordination/evidence/p19-emulator/ci-apk-build-metadata.json
docs/coordination/evidence/p19-emulator/landscape-api29.png
docs/coordination/evidence/p19-emulator/metering-api29.png
docs/coordination/evidence/p19-emulator/portrait-api29.png
docs/coordination/evidence/p19-emulator/settings-landscape-api29.png
docs/coordination/evidence/p19-emulator/validation-ci.json
docs/coordination/evidence/p19-emulator/validation-local.json
tools/android_permission_smoke.py
tools/apk_bundle.py
tools/test_apk_bundle.py
```
