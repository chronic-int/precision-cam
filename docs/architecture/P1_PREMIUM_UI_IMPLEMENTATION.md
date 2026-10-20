# P1.9 — Implementação da interface Obsidian Optics

Data: 2026-10-20. Branch `p1/codex-camera-runtime`.
Referência lida directamente por Git, sem merge:
`p1/antigravity-camera-ux` em `02db3b94f653872d788b1436a56d247d10815b0c`,
`docs/ux/P1_PREMIUM_REDESIGN.md`, blob `859a24d4b2cb12500b872cadead86b61924c126e`.
Este documento não altera os ficheiros de UX do Antigravity.

## Componentes e responsabilidade

| Ficheiro em app/src/main/kotlin/com/precisioncam/app/ | Responsabilidade |
| --- | --- |
| MainActivity.kt | Launchers de permissão/SAF, abertura da fotografia, invocação explícita do Sharesheet e ViewModel; sem layout monolítico |
| ui/ObsidianTheme.kt | Cores, contraste de superfícies e tipografia numérica tabular |
| ui/CameraScreen.kt | Composição adaptativa, barra superior, tray, painéis de zoom/EV, folhas técnicas e feedback |
| ui/CameraControls.kt | Ícones vectoriais, alvos acessíveis, obturador de duas peças, troca de câmara e miniatura |
| ui/CameraViewfinder.kt | PreviewView FIT_CENTER, gestos, grelha, retícula e EV contextual |
| ui/CameraSafetyPanels.kt | Recuperação, permissão, thermal lockout, retenção, exportação e mensagens de estado |
| media/PhotoThumbnail.kt | Descodificação limitada e rotação/reflexão EXIF da miniatura real, fora da thread principal |
| feedback/FeedbackReport.kt | Exportação textual voluntária com campos estritamente permitidos |
| camera/CaptureMeasurements.kt | Observações da última aquisição e fila limitada de metadados, sem evidência de capacidades reutilizável |

Os contratos de preview/exposição/processamento/gravação/publicação não foram
fundidos. A mudança visual não permite outra fotografia enquanto o trabalho
limitado actual estiver ocupado. O preview pode continuar activo durante a gravação.

## Correspondência com o desenho

- Cabeçalho técnico retirado do viewfinder e colocado em **About and capture
  measurements**. Barra de instrumentos com 48 dp: ajuste explícito aos 44 dp
  desenhados, para conservar alvos Android de pelo menos 48 dp.
- Paleta obsidiana, superfícies translúcidas, contornos discretos, números tabulares
  e posição central da fotografia. Não se usa blur caro em tempo real.
- Preview com rectângulo ajustado à proporção observada e à orientação; FIT_CENTER
  preservado. Não se corta nem estica a imagem para preencher o ecrã.
- Painel inferior com horizonte PHOTO e captura de 88 dp; em paisagem passa para
  uma coluna lateral de 104 dp, conservando os três controlos principais.
- Obturador de 76/60 dp, pequena resposta ao toque, haptic respeitando Android e
  sinal de aquisição sem blackout do preview. Ocupado/publicação continuam distintos.
- Galeria com miniatura efectivamente descodificada do último URI publicado, ou
  de um JPEG retido. Se não houver imagem legível, aparece apenas o ícone, sem
  fotografia simulada. Retenções abrem primeiro o painel com aviso e exportação.
- Troca de câmara por ícone, apenas com mais de uma escolha, desactivada quando
  necessário. A animação não substitui a nova geração e a verificação da sessão.
- Zoom por pinch ou pill/painel contextual com slider acessível; pedidos coalescidos
  enquanto CameraX confirma o anterior, e descartados ao mudar geração/permissão.
  Sem atalhos 0,6×/3× ou afirmações de lentes ópticas não verificadas.
- Toque no viewfinder com retícula e EV contextual. EV também acessível por controlo
  superior e slider, com reposição a zero. A retícula desaparece após inactividade.
- Grelha 3×3 funcional. O tray contém apenas opções implementadas. About e feedback
  ficam fora do percurso principal de captura.
- Em paisagem, os três atalhos secundários ocupam uma linha; a deslocação continua
  disponível para janelas pequenas ou letras maiores. A animação não é usada como
  sinal de que um destino acessível já está visível.
- O PreviewView tem descrição e acção de medição ao centro para acessibilidade.
  Grelha, opt-in de diagnóstico e sliders associam explicitamente nome, valor e
  acção. Os testes nativos seguem o nó de acção do botão Material que contém o texto.

## Limites deliberados do blueprint

O nome `PhotoRepository.latestThumbnail` do desenho não existia. A implementação
real é `PhotoThumbnail.load(context, uri)`; não se criou uma API fictícia só para
coincidir com a ilustração.

Não são apresentados AF/AE LOCK persistente, horizonte/sensor de nível, régua radial
de zoom, haptics de limiares ópticos, timer, troca de proporção, mirror configurável,
flash AUTO ou torch persistente sem implementação/qualificação. O zoom contextual
usa um slider acessível em vez da régua radial proposta. Estes pontos ficam
explicitamente para revisão posterior; a visão de produto e os 13 modos permanecem
intactos. Não representam uma alteração unilateral ao âmbito aprovado de uma release.

A mensagem verde significa apenas que o autofocus reportou sucesso. Não prova
nitidez nem bloqueio permanente de AF/AE. Foco fixo/medição sem AF têm outra mensagem.
O estado AF/AE da fotografia só aparece quando há correspondência exacta de frame.

FIT_CENTER elimina o corte do layout, mas não prova campo de visão idêntico entre
streams do fabricante. Não se criou um ViewPort com recorte/recompressão do JPEG
para fazer parecer que a correspondência foi medida. A proporção negociada é
mostrada em About; diferenças de enquadramento/espelho precisam da grelha física.
O preview frontal e o JPEG podem diferir no espelho. Não se promete WYSIWYG universal.

## Segurança e feedback

Permissão negada ou revogada, indisponibilidade, falta de espaço, falha de gravação,
retenção privada, retry limitado e bloqueio térmico mantêm caminhos visíveis.
O aviso de retenção continua a explicar a perda por desinstalação/limpeza de dados.
O marcador de retenção persiste na barra superior, mesmo quando uma mensagem
transitória desaparece. Não se anuncia publicação antes da confirmação do repositório.
Uma falha fotográfica anterior conserva um aviso próprio mesmo quando o preview
recupera; o diagnóstico continua a indicar PHOTO_CAPTURE_FAILED. Só a próxima
admissão de obturador inicia um resultado novo. A recuperação do preview não apaga
a falha nem a confunde com o resultado de exportação de uma retenção.

**Voluntary feedback** é aberto pelo utilizador. Mostra o texto integral antes de
**Share report…**. Só esse botão abre o Android Sharesheet; o utilizador escolhe
o destinatário. Não há servidor, envio em background, SDK de telemetria ou nova
permissão de rede. Medições da última captura são opt-in e desligadas por defeito.

Campos automáticos: schema, versão/código da aplicação, API Android, categoria de
ecrã, etapa e código de estado controlados. Descrição livre limitada a 2000 caracteres,
com aviso para não escrever informação pessoal. A opção de medições só inclui
dimensões, bytes, facing, tempos relativos, estados AF/AE permitidos, ISO/exposição
e confirmação de preservação do JPEG. Não se incluem fotos, serial, IDs de câmara,
URI, caminhos, EXIF bruto, timestamps absolutos, hash da imagem, fingerprint ou logs.
Texto escrito voluntariamente pode conter dados pessoais; a pré-visualização não
é um classificador capaz de garantir anonimização dessa descrição.

## Verificação

Resultados, SHA do código testado, APK e limitações de retrato/paisagem constam de
[P1_PREMIUM_REDESIGN_REPORT.md](../coordination/P1_PREMIUM_REDESIGN_REPORT.md).
Não se reutiliza a confirmação visual da versão anterior como aceitação deste UI.
As imagens em `docs/coordination/evidence/p19-emulator/` são screenshots autorizados
de uma cena virtual de teste, sem fotografias do proprietário. Não medem qualidade
fotográfica nem orientação física. Tamanho de letra ampliado, leitor de ecrã,
ergonomia táctil e relação preview/JPEG em hardware exigem revisão adicional.
