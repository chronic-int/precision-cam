# P1.9 — Investigação da qualidade fotográfica

Data: 2026-10-20. Branch exclusiva: `p1/codex-camera-runtime`.
Baseline: `3c45749b18e0d0b6ba110bea243182f7f58407ae`.
Os commits e resultados finais desta entrega estão em [P1_PREMIUM_REDESIGN_REPORT.md](P1_PREMIUM_REDESIGN_REPORT.md).

## O que foi demonstrado e o que falta medir

A versão anterior teve captura JPEG física num Infinix X6840/API 36, documentada em
[P1_PHYSICAL_VALIDATION_REPORT.md](P1_PHYSICAL_VALIDATION_REPORT.md). Essa prova é
histórica: não valida esta nova resolução, interface ou instrumentação.
O proprietário informou nesta sessão que o telefone está longe e a ser utilizado
remotamente. Não foi operado, não foram recolhidas fotografias e a comparação com a
aplicação nativa fica **NOT RUN / UNVERIFIED**. O proprietário executará o protocolo abaixo.

Não existe, nesta entrega, uma medição física nova de nitidez, ruído, ISP, atraso de
exposição, qualidade superior ou desempenho térmico. Nenhum resultado de emulador
ou fixture sintética substitui essas medições.

## Percurso real e achados

`CameraX → ImageCapture(JPEG) → ImageProxy → cópia limitada → original privado
atómico → JPEG derivado/EXIF → MediaStore ou retenção privada/SAF`.

| Ponto | Achado no código e alteração |
| --- | --- |
| Resolução pedida | Antes: 1920×1440 com preferência pelo tamanho inferior mais próximo. Isto podia limitar o detalhe disponível, mas não demonstra a resolução física efectivamente usada em todos os aparelhos. Agora: preferência pelo maior tamanho normal 4:3 anunciado que caiba em 12,5 MP; fallback para outro formato limitado quando necessário. CameraX continua a negociar a combinação. |
| Limite de recursos | `JpegCapturePolicy` usa aritmética Long, exclui tamanhos acima de 12,5 MP e não activa modos de resolução ultra-alta. Mantém-se a admissão de um JPEG, 32 MiB e um terço do heap livre. A memória dos buffers do fornecedor não foi medida. |
| Compressão | Pedido explícito de qualidade 95, preservado. `CAPTURE_MODE_MINIMIZE_LATENCY` permanece activo. 95 é um pedido ao pipeline, não uma medição da compressão real nem uma garantia perceptual. |
| Recompressão própria | Não há `Bitmap.compress` no percurso de produção. A descodificação parcial valida o ficheiro ou cria a miniatura; não substitui os bytes guardados. A escrita EXIF é agora acompanhada por uma comparação dos dados JPEG codificados, incluindo tabelas/dimensões/scans e excluindo APP/COM. Alteração desses dados impede publicação e conserva o original. |
| Integridade de publicação | Mantêm-se cópia/fsync, verificação de igualdade e confirmação de linha não pendente antes de anunciar publicação. Uma fotografia retida não é anunciada como guardada na galeria. |
| EXIF | Preservam-se exposição, ISO, abertura, distância focal, compensação, programa/medição, flash, cor, data fotográfica e MakerNote. GPS e identificadores privados conhecidos continuam a ser removidos. A orientação é atribuída a partir da rotação do ImageProxy. Isto não prova todos os ângulos/mirrors físicos. |
| AF/AE | O sucesso de `FocusMeteringResult` não prova nitidez; em certas condições sem AF pode mesmo devolver true. Há mensagens distintas para AF reportado, AF não confirmado, apenas medição e falha. Não se anuncia AF/AE persistentemente bloqueado. |
| Distância de focagem | A característica Camera2, em dioptrias, é um limite anunciado, não uma medição da distância ao objecto. Foco fixo nunca se transforma em AF bem-sucedido. |
| Toque | O ponto é entregue a `PreviewView.meteringPointFactory`, no próprio rectângulo FIT_CENTER, sem coordenadas normalizadas inventadas. A retícula representa o ponto pedido; a conclusão do pedido não prova nitidez. |
| Frente/traseira | Gerações, capacidades, resoluções e resultados mantêm-se independentes. O preview frontal pode ser espelhado e o JPEG não; não foi activado um falso controlo de espelho. A comparação física continua necessária. |

## Medições acrescentadas

`CaptureMeasurements` guarda, apenas em memória, a última aquisição. A folha
**About and capture measurements** apresenta os valores disponíveis:

- resolução negociada, dimensões do ImageProxy, dimensões/bytes do JPEG final;
- qualidade JPEG pedida, modo de captura, orientação EXIF e rotação requerida;
- ISO e tempo de exposição lidos do JPEG, com ausência explicitamente desconhecida;
- tempo entre admissão do obturador e callback, e até ao resultado de armazenamento;
- AF/AE, exposição e ISO de `TotalCaptureResult` **apenas quando o timestamp do
  sensor coincide exactamente com o ImageProxy na mesma geração**;
- atraso até à exposição apenas quando existe essa correspondência e Camera2
  declara timestamps REALTIME comparáveis com `elapsedRealtimeNanos`.

A fila de metadados contém no máximo 64 frames e é invalidada com a sessão. Não se
usa o último frame de preview como se fosse o resultado da fotografia. A ausência
de correspondência é `unavailable`; timestamp UNKNOWN, valor anterior ao comando
ou campo ausente não produz um atraso fabricado. O callback não é o instante de
exposição. Os tempos partem da admissão no coordenador, não do contacto físico do
dedo nem da entrega do evento Android. A publicação pode falhar; o tempo até ao
resultado de armazenamento, por si só, não prova publicação.
Timestamps não positivos são rejeitados. Esta protecção surgiu durante a investigação
do AVD Windows API 29, que mostrou valores repetidos/não positivos e timeout de JPEG.
O finding permanece aberto; nem esses valores nem a existência de preview demonstram
que uma fotografia tenha sido adquirida. A correspondência não foi relaxada para
fazer o emulador passar.

Os valores EXIF vêm do pipeline do fabricante; a sua disponibilidade e exactidão
não foram calibradas. Não se inferem velocidade do sujeito ou motion blur apenas
a partir de ISO/exposição. Uma exposição longa e movimento são hipóteses a testar.

### Observação limitada no emulador, sem equivalência a sensor físico

No commit `e33f123d1c651594b347edcc2b7d3d23e16fb5a9`, uma aquisição manual da
cena virtual API 29 produziu resolução negociada/adquirida/final de **1280×960**,
214016 bytes, JPEG pedido 95, EXIF ISO 100 e 0,01 s, orientação 6. O resultado
Camera2 coincidiu exactamente na geração/timestamp: AF INACTIVE, AE CONVERGED,
ISO 100 e 10000000 ns. O JPEG codificado permaneceu igual após sanitização EXIF.
Isto confirma a ligação entre observações desta execução e o ficheiro, não a
qualidade de um sensor/ISP. O limite de 12,5 MP não faz upsampling de câmaras menores.

Comando→callback: 1468,096619 ms; comando→resultado de armazenamento: 4252,11469 ms.
São uma amostra de emulação Windows e incluem trabalho distinto; não são latência
fotográfica física nem tempo puro de exposição. Comando→exposição ficou `null`:
as condições de fonte REALTIME e instantes comparáveis não estavam reunidas;
este relatório não exporta os timestamps para deduzir qual condição falhou.
O pedido de focagem/medição apresentou **Metering request completed**, sem
anunciar sucesso de AF ou nitidez. Os dados foram
obtidos por opt-in manual na pré-visualização do relatório local, sem abrir o
Sharesheet ou efectuar envio. [Observação sanitizada](evidence/p19-emulator/capture-observation.json).

## Protocolo físico comparativo a executar pelo proprietário

1. Confirmar a versão `0.1.9-p1-dev`, versionCode 3, certificado compatível e SHA do
   APK constante do relatório final. Não instalar um APK CI com outro certificado
   sobre dados privados sem uma estratégia de cópia/actualização aprovada.
2. Limpar a lente e usar apoio fixo, distância marcada e iluminação estável. Usar
   uma folha de texto de teste sem nomes/dados pessoais e objectos não privados.
   Registar orientação, distância, apoio, luz e se o sujeito se moveu.
3. Usar Natural JPEG, 1×, EV 0 e flash desligado em ambas as aplicações. Registar
   HDR/IA/noite, filtros, proporção e resolução da aplicação nativa; se não for
   possível igualar, declarar a diferença. Não confundir zoom lógico com outra lente.
4. Fazer três pares por cena, alternando a ordem entre aplicações. Repetir uma
   série com AF ao centro e outra com toque no mesmo alvo; aguardar a conclusão e
   registar também pedidos não confirmados. Não eliminar fotografias desfocadas
   da amostra. Registar aquecimento e pausas sem assumir segurança térmica.
5. Repetir cada cena para frente e traseira quando ambas permitirem o mesmo alvo.
   Para curta distância, aproximar por passos marcados até aparecer perda de foco;
   não declarar uma distância mínima medida a partir da característica em dioptrias.
6. Confirmar galeria/Review, orientação e os quatro extremos do enquadramento.
   Usar texto assimétrico para identificar espelho frontal; comparar também em
   retrato e paisagem. Não comparar recortes diferentes como se fossem detalhe igual.
7. Na aplicação, consultar as medições da última captura. Opcionalmente activar
   **Voluntary feedback → Include last-capture measurements** e guardar/partilhar
   apenas o texto revisto. Na aplicação nativa, registar os detalhes disponíveis;
   campos ausentes ficam UNKNOWN. Não são necessários uploads de fotografias.

| Cena | Material/condições | Comparação a registar | Estado actual |
| --- | --- | --- | --- |
| Texto/detalhe fino | Folha impressa com linhas pequenas e grelha, câmara apoiada | Dimensões, bordas, textura, halos, legibilidade no mesmo enquadramento | NOT RUN |
| Curta distância | Objecto com textura e régua, passos de distância conhecidos | AF reportado, desfocagem, distância efectiva e campo de visão | NOT RUN |
| Interior | Luz constante, cena estática, sem cintilação variável | Exposição/ISO, cor, ruído em área uniforme, nitidez | NOT RUN |
| Luz natural | Luz estável, sem apontar para o sol | Detalhe, altas luzes, sombras e contraste | NOT RUN |
| Baixa luminosidade | Mesmo alvo com iluminação reduzida e apoio; depois à mão | Exposição/ISO, tremor, ruído e perda de textura, resultados HDR/noite declarados | NOT RUN |
| Movimento | Objecto não pessoal com movimento repetível, trajecto/distância marcados | Blur direccional, consistência de AF, atraso real quando mensurável | NOT RUN |
| Frente/traseira | Repetir as cenas e o texto assimétrico | Resolução, espelho, enquadramento, exposição e orientação por câmara | NOT RUN |

Tabela de registo por amostra (valores em branco nunca significam zero):

```text
cena / par / aplicação / versão / frente-traseira / retrato-paisagem
distância / apoio / iluminação / movimento / ordem / zoom / EV / flash / HDR-IA
resolução negociada / resolução final / bytes / ISO / exposição / orientação
AF pedido e resultado / AF-AE do frame exacto ou UNKNOWN
comando→callback / comando→resultado de armazenamento / comando→exposição ou UNKNOWN
publicado ou retido / diferença de enquadramento / espelho / observações visuais
```

Comparar primeiro o campo de visão, depois recortes equivalentes. Inspecção a 100%
e comparação redimensionada respondem a perguntas diferentes; identificar qual foi
usada. Não atribuir blur a compressão sem excluir movimento, distância, falha de AF
e tempo de exposição. Não usar o tamanho do ficheiro como pontuação de qualidade.
Uma comparação quantitativa exige alvo, geometria e iluminação calibrados; não se
produz uma pontuação de superioridade com cenas diferentes.

## Próximas decisões técnicas

- Medir o ganho/custo da nova resolução antes de aumentar o limite ou mudar para
  MAXIMIZE_QUALITY. Não alterar simultaneamente vários parâmetros no benchmark.
- Investigar o flash não exposto na validação física anterior sem transformar a
  chave anunciada em prova de funcionamento.
- Comparar AF/AE, EXIF e timing por câmara real; estudar estratégias para movimento
  e baixa luz só depois dessa evidência. Sem RAW, Video ou processamento neural.

Referências primárias: [ImageCapture.Builder](https://developer.android.com/reference/androidx/camera/core/ImageCapture.Builder),
[FocusMeteringResult](https://developer.android.com/reference/androidx/camera/core/FocusMeteringResult),
[Camera2Interop.Extender](https://developer.android.com/reference/androidx/camera/camera2/interop/Camera2Interop.Extender),
[CameraCharacteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics).
O projecto permanece fixado em CameraX 1.6.2; referências actuais podem também
descrever APIs alpha posteriores, que não foram adoptadas nesta entrega.
