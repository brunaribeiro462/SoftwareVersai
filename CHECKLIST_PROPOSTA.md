# Checklist de Alinhamento com a Proposta

Data da analise: 22/05/2026

## Resumo executivo

O MVP atual esta alinhado com a direcao geral da proposta, principalmente na Etapa 1 e em parte da Etapa 2. Ja existe uma aplicacao web local com API, banco SQLite, upload dos dois PDFs, processamento inicial, cruzamento por Order ID, tela de separacao, conferencia e resumo.

O principal ponto ainda pendente e validar e ajustar a leitura dos PDFs com arquivos reais da cliente. O parser atual esta preparado com regras heuristicas, mas ainda nao foi calibrado nos layouts reais da Amazon.

Tambem ha uma divergencia de stack na proposta: ela menciona Flask na Etapa 2, mas o projeto atual usa FastAPI. Tecnicamente, FastAPI atende melhor a necessidade de API local documentada e ja entrega `/docs` automaticamente. Se for necessario manter Flask por compromisso comercial, sera preciso migrar; caso contrario, recomendo manter FastAPI.

## Observacao sobre prazos

- Etapa 1 na proposta: conclusao prevista em 17/05/2026.
- Data atual: 22/05/2026.
- Comentario: essa data ja passou. Recomenda-se ajustar o cronograma formal antes de enviar novas versoes do documento para a cliente.

---

## Etapa 1 - Base Operacional do Sistema

Investimento previsto: R$ 700

Previsao original: 17/05/2026

### Importacao e processamento de documentos no backend

- [x] Upload da Guia de Remessa em PDF.
- [x] Upload das Etiquetas de Envio em PDF.
- [x] Validacao inicial dos arquivos enviados.
- [x] Leitura automatizada dos documentos com PyMuPDF.
- [~] Extracao estruturada de Order ID.
- [~] Extracao estruturada de SKU.
- [~] Extracao estruturada de nome do produto.
- [~] Extracao estruturada de quantidade.
- [~] Extracao estruturada de codigo logistico / rastreio.
- [~] Padronizacao das informacoes para analise interna.

Comentario: a estrutura existe, mas a confiabilidade depende dos PDFs reais. A proxima tarefa critica e testar com a Guia Exemplo e as Etiquetas reais para ajustar os padroes de leitura.

### Cruzamento automatizado de informacoes

- [x] Comparacao entre Guia de Remessa e Etiquetas.
- [x] Associacao por Order ID.
- [x] Organizacao dos pedidos processados em lote.
- [x] Identificacao inicial de inconsistencias.

Comentario: ja ha criacao de lote, contagem de etiquetas, contagem de pedidos na guia, pedidos encontrados nos dois arquivos e divergencias.

### Banco de dados local integrado

- [x] Implementacao de banco SQLite local.
- [x] Registro permanente dos lotes processados.
- [x] Armazenamento de pedidos.
- [~] Armazenamento de produtos.
- [x] Armazenamento de SKUs.
- [x] Armazenamento de quantidades.
- [x] Armazenamento de etiquetas / codigos de rastreio.
- [x] Armazenamento de status operacionais.
- [~] Estrutura preparada para futuras expansoes.

Comentario: hoje o produto fica como texto dentro do pedido. Se a cliente precisar historico por produto, relatorios por SKU ou cadastro com imagem, vale separar uma tabela propria de produtos.

### Interface operacional inicial

- [x] Painel web local.
- [x] Possibilidade tecnica de acesso por outros dispositivos na mesma rede.
- [x] Visualizacao dos pedidos processados.
- [x] Status de conferencia: pendente.
- [x] Status de conferencia: conferido.
- [x] Consulta simplificada por Order ID ou rastreio.
- [x] Conferencia visual de dados.
- [x] Ambiente funcional para operacao diaria em MVP.

Comentario: a tela foi adaptada para o visual enviado como referencia, com quatro etapas: Upload, Separacao, Conferencia e Resumo.

### Configuracao tecnica

- [x] Aplicacao dockerizavel.
- [x] Arquivo `docker-compose.yml`.
- [x] Arquivo `Dockerfile`.
- [x] Dependencias listadas em `requirements.txt`.
- [~] Manual de instalacao local.
- [~] Manual de configuracao inicial.
- [~] Testes operacionais basicos.

Comentario: o `README.md` ja tem instrucao inicial. Falta transformar isso em manual mais amigavel para cliente final, com prints e passo a passo.

---

## Etapa 2 - API, regras de negocio, endpoints e integracao ao backend

Investimento previsto: R$ 500

Previsao original: 14/06/2026

### Servidor web e API

- [x] Servidor web implementado.
- [x] API local implementada.
- [x] Documentacao automatica da API em `/docs`.
- [!] Stack diferente da proposta: implementado em FastAPI, proposta menciona Flask.

Comentario: FastAPI e uma escolha adequada para o MVP. Entrega performance, validacao e documentacao automatica. So migraria para Flask se isso for uma exigencia contratual.

### Busca e consulta

- [x] Busca individual por Order ID.
- [ ] Busca por SKU.
- [ ] Busca por nome de produto.
- [~] Pesquisa rapida para localizacao de pedidos.
- [ ] Filtragem operacional avancada.

Comentario: a consulta atual esta focada em bipagem por codigo de rastreio ou Order ID. Falta criar endpoints e campos de tela para busca por SKU e produto.

### Gestao de conferencia

- [x] Organizacao por fila de processamento.
- [x] Controle de pedidos pendentes.
- [x] Controle de pedidos conferidos.
- [~] Rastreamento operacional.
- [ ] Historico de movimentacao.
- [~] Conferencia detalhada por item.

Comentario: o status de conferencia funciona. Falta historico com eventos, por exemplo: criado, consultado, conferido, usuario/dispositivo e horario.

---

## Etapa 3 - Leitura por Celular / Codigo de Barras

Investimento previsto: R$ 300

Previsao original: 28/06/2026

### Acesso mobile

- [x] Interface responsiva inicial.
- [x] Acesso web pelo navegador do celular, desde que o computador servidor esteja acessivel na rede.
- [x] Sem necessidade de app instalado.
- [ ] Teste real em celular na rede local.

Comentario: tecnicamente a tela pode ser acessada pelo celular, mas falta testar com IP local, firewall do Windows e rede da cliente.

### Leitura por camera integrada

- [ ] Captura de codigo de barras pela camera.
- [ ] Leitura rapida de etiquetas por camera.
- [x] Consulta automatica ao banco por codigo digitado/bipado.
- [x] Exibicao instantanea de produto.
- [x] Exibicao instantanea de SKU.
- [x] Exibicao instantanea de quantidade.
- [x] Exibicao instantanea de pedido vinculado.

Comentario: a versao atual atende leitor USB que funciona como teclado. Para camera de celular, falta integrar uma biblioteca JavaScript de barcode scanning, como ZXing ou html5-qrcode.

### Integracao completa

- [x] Comunicacao direta com banco de dados.
- [~] Atualizacao em tempo real.
- [x] Registro automatico das conferencias.

Comentario: a atualizacao acontece ao marcar pedidos. Para tempo real entre varios dispositivos, pode ser necessario WebSocket ou polling automatico.

---

## Arquivos finais previstos para entrega

- [x] Aplicacao principal do sistema em Python.
- [x] Banco de dados local utilizando SQLite.
- [x] Scripts de processamento e automacao.
- [x] API local com endpoints configurados.
- [~] Endpoint para receber imagem de outros dispositivos.
- [x] Interface web compativel com desktop/mobile.
- [x] Arquivos de configuracao do sistema.
- [~] Instalacao de dependencias facilitada.
- [~] Documentacao basica de uso e instalacao.
- [ ] Backup inicial estruturado do sistema.

Comentario: o backup pode ser implementado copiando o arquivo SQLite e a pasta de uploads para uma pasta datada, com um endpoint ou script simples.

---

## O que falta priorizar agora

1. Receber e testar os PDFs reais da cliente.
2. Ajustar o parser para os layouts reais da Guia de Remessa e Etiquetas.
3. Implementar busca por SKU e nome de produto.
4. Adicionar historico de movimentacao.
5. Criar cadastro ou associacao de imagem do produto por SKU.
6. Implementar leitura por camera no celular.
7. Criar manual de instalacao e uso para cliente final.
8. Criar rotina simples de backup.
9. Testar acesso em rede local a partir de outro computador/celular.

## Riscos e comentarios comerciais

- O maior risco tecnico e a qualidade dos PDFs. Se forem PDFs com texto pesquisavel, o caminho atual e bom. Se forem imagens, sera necessario OCR.
- A proposta fala em Flask, mas o projeto atual usa FastAPI. Recomendo ajustar o texto comercial para "servidor web/API em Python" ou "FastAPI".
- A Etapa 1 tem data de conclusao anterior a data atual. Recomenda-se revisar o cronograma.
- O valor proposto e compativel com MVP simples, mas escopo como camera, imagens de produtos, historico e acesso em rede deve ser bem delimitado para evitar crescimento descontrolado.

