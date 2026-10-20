# P1.9 — Relatório técnico do redesign e investigação JPEG

Data: 2026-10-20. Branch exclusiva: `p1/codex-camera-runtime`.
Entrega para revisão independente; não é aceitação da P1 nem autorização de release.

## Identidades e segurança

| Referência | SHA |
| --- | --- |
| Baseline Codex | `3c45749b18e0d0b6ba110bea243182f7f58407ae` |
| Qualidade/contratos/medição JPEG | `3b915897489f999afa7f7d1e6adf07fb72246e6d` |
| Interface/feedback/versão e testes novos | `25fd7009c54c6d9808acaab85f046395d5321b1e` |
| Supporting UX consultado por Git | `02db3b94f653872d788b1436a56d247d10815b0c` |
| main e integration/p0, observados antes do trabalho | `5030c2648eedda8e81121e0ebd9c9cfcb7878990` |

Foi reutilizado o worktree isolado existente. Não se criou outra branch, não se
fez merge/reset/force-push, nem se alterou a branch do Antigravity, o destino oficial
ou a visibilidade privada. Os caminhos de UX/QA/modos/site pertencentes ao outro
agente não foram editados. Roadmap e todos os 13 modos preservados. Sem Video, RAW,
motor neural, publicação de APK/Release/Pages ou credenciais de release.

O commit deste relatório é documental: consultar
`git log -1 --format=%H -- docs/coordination/P1_PREMIUM_REDESIGN_REPORT.md`.
Não confundir o SHA documental com o SHA de uma compilação anterior.

## Alterações e defeitos

| Área / ficheiros | Resultado |
| --- | --- |
| core/.../camera/PhotographicQuality.kt e testes | Política limitada de resolução, aritmética segura, mensagens de foco e tempo de exposição condicionado à fonte de timestamps |
| core/.../media/JpegPayload.kt e testes | Comparação interna do conteúdo JPEG codificado, sem exportar um hash identificável da imagem |
| app/.../camera/AndroidCapabilityProbe.kt, CameraCoordinator.kt, CaptureMeasurements.kt | Resolução fotográfica negociada até 12,5 MP, observações limitadas por geração/timestamp, exposição/ISO/AF/AE e tempos relativos da aquisição |
| app/.../media/PhotoRepository.kt | Metadados fotográficos preservados, auditoria contra recompressão durante sanitização, dimensões/ISO/exposição do ficheiro final; publicação e recuperação conservadas |
| MainActivity.kt e ui/*.kt | Retirada do layout monolítico, superfícies Obsidian, barra compacta, captura acessível, zoom/pinch, retícula/EV, grelha, miniatura e recuperação |
| media/PhotoThumbnail.kt | Miniatura verdadeira, amostragem limitada e orientação EXIF; não altera a fotografia guardada |
| feedback/FeedbackReport.kt | Texto revisto e partilha explicitamente iniciada; allowlist, medições opt-in e ausência de anexos privados |
| app/build.gradle.kts, strings.xml, tools/apk_bundle.py e testes | `0.1.9-p1-dev`, versionCode 3, identidade existente, candidatos controlados com código acima de 3; mensagens de foco rigorosas |
| CameraRuntimeTest.kt, PhotoRepositoryTest.kt, CameraPremiumUiTest.kt, FeedbackReportTest.kt | Verificação de métricas/JPEG, fixtures com detalhe, protecção de retenções preexistentes, interacção/geometria e privacidade |
| README e documentação própria | Investigação, protocolo comparativo, arquitectura UI, limites de compatibilidade e esta evidência |

Achados corrigidos: alvo fotográfico pequeno; linguagem de foco excessivamente
afirmativa; cabeçalho/painel volumosos; controlos de texto; ausência de miniatura;
falta de observações mensuráveis do JPEG. O pedido JPEG 95 e o modo de captura
anterior permanecem, permitindo isolar a investigação da resolução.

Desvios do blueprint, incluindo ausência de locks/timer/aspect/nível/ópticas sem
implementação, estão explícitos na
[arquitectura UI](../architecture/P1_PREMIUM_UI_IMPLEMENTATION.md). Não se criaram APIs
fictícias nem se alterou a publicação para esconder estados difíceis.

## Validação em curso e evidência

Comandos locais executados:

```powershell
.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug --rerun-tasks --no-daemon --console=plain --max-workers=2
python -m unittest discover -s tools -p "test_*.py"
actionlint -shellcheck= .github/workflows/p0-verification.yml
$env:ANDROID_SERIAL = 'emulator-5580'
.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon --console=plain --max-workers=2
```

| Verificação | Estado observado até à preparação deste relatório |
| --- | --- |
| JVM | PASS: 133 testes, 0 falhas/erros/skips, execução nova |
| Python APK | PASS: 23 testes, incluindo rejeição de candidato controlado com código 3 |
| Configuração/build/debug test APK/Lint | PASS final: 85 tarefas executadas com --rerun-tasks, 2m46, Lint sem issues. Primeira passagem corrigida de 2m29 é evidência intermédia |
| Workflows | PASS actionlint; ShellCheck NOT RUN (não disponível). Definição/triggers e gate de repositório privado preservados |
| Primeira instrumentação API 29 local | FAIL: 11 casos, 8 PASS, 2 FAIL de preview, 1 skip legacy. Serviço Android declarou zero câmaras apesar de emulação configurada. Falha registada; não contada como PASS |
| Segunda instrumentação API 29 local | FAIL: 8 PASS, 2 FAIL, 1 skip. Back virtualscene disponível, frente emulada ausente apesar da feature declarada; inicialização falhou no teste UI e a aquisição JPEG não terminou no teste de runtime. Causa da aquisição não atribuída automaticamente ao ambiente |
| Repetição API 29 / CI do SHA final | Em execução; resultado final será registado após conclusão |
| Instalação/teste físico desta versão | NOT RUN: proprietário informou que o telefone está longe/em uso remoto |
| Benchmark contra câmara nativa | NOT RUN: protocolo preparado para execução posterior pelo proprietário |
| Screenshots desta versão | NOT RUN: não há autorização afirmativa para recolha; não foram guardados screenshots novos |

O primeiro erro de compilação foi um recurso acrescentado depois da geração de R
numa passagem intermédia. A primeira passagem de Lint detectou problemas de locale,
recursos antigos, parâmetros de Modifier e acessibilidade do toque; foram corrigidos,
sem baseline ou supressão das regras. Os passes posteriores substituem essas
tentativas intermédias e não apagam o seu histórico.

## Riscos e próximos passos

| Prioridade | Estado / acção |
| --- | --- |
| HIGH | Validação física nova de resolução, AF/AE, nitidez, blur, exposição, frente/traseira, orientação e estabilidade: NOT RUN. Executar o [protocolo](P1_IMAGE_QUALITY_INVESTIGATION.md) |
| HIGH | Aceitação visual no telefone e acessibilidade completa: pendentes; emulador não substitui ergonomia física |
| HIGH | Finding API 28 de câmara/HAL/System UI permanece OPEN, sem atribuição automática de causalidade |
| MEDIUM | Flash não exposto no telefone anterior continua OPEN; sem prova nova de disparo |
| MEDIUM | Campo de visão/espelho entre preview e fotografia não foi medido em hardware; FIT_CENTER não equivale a WYSIWYG universal |
| MEDIUM | Memória/latência e térmica com resolução maior, 16 KiB, escrita interrompida/disk-full e SAF externo precisam de testes físicos |
| MEDIUM | Resultado Camera2 exacto pode não estar disponível; os campos ficam UNKNOWN, sem herdar frame de preview |
| LOW | Régua radial, lock AF/AE, timer, outras proporções, nível e mirror configurável: sem controlos fictícios; rever incrementos posteriores |
| BLOCKED para distribuição controlada | Certificado persistente do proprietário e aprovação de distribuição continuam necessários |

A comparação deve isolar condições de luz, distância, movimento e processamento
nativo. Não existe evidência de superioridade fotográfica nesta entrega.
O proprietário conserva a decisão de prioridades posteriores e a aceitação visual;
não se alterou o âmbito de uma release já aprovada.

**Recomendação provisória:** aguardar a conclusão das verificações desta versão e,
depois, nova revisão pelo proprietário/ChatGPT e comparação física. Nenhuma
conclusão deste relatório aprova integração ou distribuição automaticamente.
