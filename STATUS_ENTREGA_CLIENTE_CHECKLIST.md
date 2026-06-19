# Checklist de Status do Projeto

Projeto: Sistema de Conferência de Expedição  
Data: 25/05/2026

[x] Concluído
[~] Parcialmente concluído
[ ] Pendente

## 1. Resumo Geral

- [x] Upload da Guia de Remessa em PDF.
- [x] Upload das Etiquetas de Envio em PDF.
- [x] Leitura automática dos dados principais da Guia de Remessa.
- [x] Tentativa de leitura automática das Etiquetas de Envio por OCR.
- [x] Cruzamento dos pedidos usando Order ID.
- [x] Identificação de pedidos encontrados, pendentes ou com divergência.
- [x] Salvamento dos dados em banco local SQLite.
- [x] Consulta por Order ID ou código de rastreio.
- [x] Marcação de pedidos como conferidos.
- [x] Resumo do lote processado.
- [x] Acesso pelo navegador no computador principal.
- [x] Acesso por outros dispositivos na mesma rede.
- [x] Execução via Docker.
- [~] Validação com arquivos reais de diferentes dias.

**Comentários**

O MVP funcional já existe e está testável. O ponto mais importante agora é validar a leitura com mais arquivos reais, porque OCR e layouts de PDF podem variar.

## 2. Estrutura Principal

- [x] Backend em Python.
- [x] Interface web.
- [x] Banco SQLite.
- [x] Processamento de PDFs.
- [x] Padronização interna dos dados extraídos.
- [x] Arquivos de configuração e dependências do sistema.
- [x] Ambiente Docker.

**Comentários**

Estrutura principal concluída para MVP. A API local fica detalhada na seção **16. Etapa 2 da Proposta - API e Regras de Negócio**.

## 3. Upload dos Documentos

- [x] Tela para upload das Etiquetas de Envio.
- [x] Tela para upload da Guia de Remessa.
- [x] Validação inicial de arquivos PDF.
- [x] Salvamento dos arquivos enviados para processamento.

**Comentários**

Fluxo de upload está funcional. Ainda pode receber melhorias visuais, mensagens de erro mais detalhadas e validação de tamanho/tipo mais amigável.

## 4. Leitura da Guia de Remessa

- [x] Leitura de PDF com texto pesquisável.
- [x] Extração de Order ID.
- [x] Extração de SKU.
- [x] Extração de nome do produto.
- [x] Extração de quantidade.
- [x] Organização dos dados em pedidos dentro de um lote.
- [~] Validação com mais modelos de Guia de Remessa.

**Comentários**

A leitura funcionou para o modelo testado. Falta confirmar se a Amazon mantém o mesmo layout em outros dias/lotes e se pedidos com múltiplos produtos aparecem sempre no mesmo padrão.

## 5. Leitura das Etiquetas de Envio

- [x] Tentativa de OCR da página inteira.
- [x] Tentativa de OCR em regiões específicas da etiqueta.
- [x] Tentativa de identificação de Order ID.
- [x] Tentativa de identificação de código de rastreio.
- [x] Associação por sequência quando o OCR não consegue ler algum dado.
- [x] Processamento bem-sucedido do lote de exemplo com 6 etiquetas, 6 pedidos e 0 erros.
- [~] Validação da precisão do OCR com muitos arquivos reais.
- [~] Validação da estabilidade das regiões de leitura da etiqueta.

**Comentários**

As etiquetas testadas vieram como imagem dentro do PDF. O OCR funcionou no lote de teste, mas não deve ser tratado como 100% garantido. É necessário testar com mais arquivos reais para ajustar casos de baixa qualidade, pequenas mudanças de layout ou leituras parciais.

## 6. Cruzamento dos Dados

- [x] Cruzamento principal por Order ID.
- [x] Associação correta quando Order ID da guia e da etiqueta batem.
- [x] Identificação de pedido presente na guia, mas ausente nas etiquetas.
- [x] Identificação de pedido presente nas etiquetas, mas ausente na guia.
- [x] Uso de sequência como apoio quando a etiqueta não pode ser lida completamente.
- [~] Avisos visuais mais fortes para associação feita por sequência.
- [~] Validação se a regra de sequência será mantida no processo real.

**Comentários**

O cruzamento por Order ID é o caminho mais seguro. A associação por sequência é útil porque reflete o processo operacional atual, mas precisa ser tratada com cuidado. Se arquivos errados forem enviados com a mesma quantidade de páginas, pode haver risco de associação incorreta.

## 7. Banco de Dados Local

- [x] Implementação de banco SQLite local.
- [x] Salvamento de lotes processados.
- [x] Salvamento de pedidos.
- [x] Salvamento de Order IDs.
- [x] Salvamento de SKUs.
- [x] Salvamento de nomes de produtos.
- [x] Salvamento de quantidades.
- [x] Salvamento de códigos de rastreio quando lidos.
- [x] Salvamento de status de conferência.
- [x] Salvamento de observações de leitura.
- [x] Salvamento de data/hora de conferência.
- [ ] Backup inicial estruturado.
- [ ] Rotina de backup automático.

**Comentários**

O banco local já atende ao MVP. As pendências desta seção ficam concentradas em backup inicial estruturado e rotina de backup automático. O histórico operacional detalhado fica na seção **16. Etapa 2 da Proposta - API e Regras de Negócio**.

## 8. Interface Web

- [x] Etapa 1: Upload e Leitura.
- [x] Etapa 2: Separação.
- [x] Etapa 3: Conferência.
- [x] Etapa 4: Resumo.
- [x] Exibição do resultado da leitura.
- [x] Contagem de etiquetas, pedidos, acertos e erros.
- [x] Consulta por código digitado ou bipado.
- [x] Tabela de pedidos processados.
- [x] Marcação de pedido como conferido.
- [x] Resumo final do lote.
- [ ] Botão de prosseguir entre etapas.
- [ ] Ajuste visual de status pendente para amarelo.
- [ ] Ajuste visual de status conferido para verde.
- [ ] Header da aplicação.
- [ ] Revisão geral de acentuação da interface.

**Comentários**

A interface está funcional em MVP. Os próximos ajustes são principalmente de usabilidade, polimento visual e clareza do fluxo operacional.

## 9. Consulta por Código

- [x] Consulta por Order ID.
- [x] Consulta por código de rastreio.
- [x] Compatibilidade com leitor USB que funciona como teclado.
- [x] Exibição do pedido encontrado.
- [x] Marcação do pedido como conferido a partir da consulta.

**Comentários**

A consulta atual cobre o fluxo principal de separação. As buscas avançadas ficam concentradas na seção **16. Etapa 2 da Proposta - API e Regras de Negócio**.

## 10. Acesso em Rede Local

- [x] Sistema acessível no computador principal.
- [x] Sistema acessível por IP local na rede.
- [x] Documentação sobre uso de `0.0.0.0`.
- [x] Documentação sobre porta `8000`.
- [x] Orientação sobre liberação no firewall.
- [~] Teste no ambiente real.

**Comentários**

Tecnicamente está pronto para rede local. Ainda precisa ser validado no ambiente real, porque firewall, roteador e políticas da rede podem interferir.

## 11. Docker

- [x] Dockerfile criado.
- [x] docker-compose.yml criado.
- [x] Instalação do Tesseract OCR dentro da imagem Docker.
- [x] Volumes para dados e uploads.
- [x] Comando de build e execução documentado.
- [x] Comando para rodar sem rebuild documentado.
- [x] Comando para parar containers documentado.
- [~] Teste de instalação em computador diferente.

**Comentários**

Docker é o caminho recomendado para entrega porque padroniza o ambiente e inclui o OCR. Falta testar em outra máquina do zero para validar a instalação completa.

## 12. Documentação

- [x] Manual de instalação.
- [x] Manual de configuração inicial.
- [x] Passo a passo Docker.
- [x] Documentação da leitura dos PDFs.
- [x] Checklist de alinhamento com a proposta.
- [x] Lista de pendências atuais.
- [x] Documento de status.
- [~] Testes operacionais básicos com lote de exemplo.
- [ ] Manual final com prints da tela.
- [ ] Guia rápido para usuário leigo.

**Comentários**

A documentação técnica e operacional já está bem encaminhada. Para entrega final, vale criar uma versão mais visual com prints, focada na pessoa que vai operar diariamente, e ampliar os testes com mais arquivos reais.

## 13. Cadastro de Produtos e Imagens

- [ ] Cadastro/base de produtos por SKU.
- [ ] Associação de imagem do produto por SKU.
- [ ] Upload de imagem do produto pela interface ou API.
- [ ] Exibição da imagem do produto na consulta/conferência.
- [ ] Uso da imagem como apoio para treinamento de funcionário.

**Comentários**

Este item é importante para a conferência visual e está pendente.

## 14. App Android

- [ ] Estrutura inicial do app Android.
- [ ] Campo para digitar código.
- [ ] Botão para ler QRCode.
- [ ] Botão para ler código de barras.
- [ ] Exibição do valor lido.
- [ ] Teste no Android Studio.
- [ ] Teste em celular real.
- [ ] Integração com a API local.
- [ ] Consulta automática ao banco pelo código lido.
- [ ] Exibição de produto, SKU, quantidade e pedido no app.

**Comentários**

O app Android ainda deve ser tratado como etapa pendente. Ele não faz parte do fluxo operacional principal neste momento.

## 15. Etapa 1 da Proposta - Base Operacional

- [~] Etapa 1 majoritariamente concluída em formato MVP.

**Comentários**

Os itens da Etapa 1 já estão detalhados nas seções 3 a 13 deste checklist. O foco restante desta etapa é validação com mais arquivos reais, principalmente para medir confiabilidade do OCR, leitura de rastreio e comportamento com lotes maiores.

## 16. Etapa 2 da Proposta - API e Regras de Negócio

- [x] API local.
- [x] Endpoints para lote.
- [x] Endpoint para consulta por código.
- [x] Endpoint para marcar pedido como conferido.
- [x] Documentação automática da API.
- [x] Organização de fila de pedidos.
- [x] Controle de pendentes e conferidos.
- [ ] Busca por SKU.
- [ ] Busca por nome de produto.
- [ ] Filtros avançados.
- [ ] Histórico detalhado de movimentação.

**Comentários**

Etapa 2 está parcialmente concluída. A proposta mencionava Flask, mas o sistema foi implementado em FastAPI. FastAPI atende ao mesmo objetivo e entrega documentação automática da API.

## 17. Etapa 3 da Proposta - Celular e Código de Barras

- [x] Interface web responsiva.
- [x] Possibilidade de acesso pelo celular via navegador.

**Comentários**

O acesso pelo navegador em celular já é possível. A parte dedicada de app Android fica concentrada na seção **14. App Android** para evitar duplicidade.

## 18. Integração entre Aplicativo, Plataforma e Banco de Dados

- [ ] Definir padrão de comunicação entre aplicativo Android e API local.
- [ ] Definir endereço base configurável da API no app.
- [ ] Criar tela/configuração no app para informar IP do computador servidor.
- [ ] Criar endpoint de teste de conexão para o app: `GET /health`.
- [ ] Criar endpoint para listar lotes disponíveis: `GET /api/batches`.
- [ ] Criar endpoint para buscar lote ativo do dia: `GET /api/batches/latest`.
- [ ] Criar endpoint para selecionar lote ativo no app: `GET /api/batches/{batch_id}`.
- [ ] Criar endpoint para consulta por código lido no app: `GET /api/batches/{batch_id}/scan/{code}`.
- [ ] Criar endpoint para consulta por Order ID: `GET /api/batches/{batch_id}/orders/by-order/{order_id}`.
- [ ] Criar endpoint para consulta por código de rastreio: `GET /api/batches/{batch_id}/orders/by-tracking/{tracking_code}`.
- [ ] Criar endpoint para consulta por SKU: `GET /api/batches/{batch_id}/orders?sku={sku}`.
- [ ] Criar endpoint para consulta por nome de produto: `GET /api/batches/{batch_id}/orders?q={texto}`.
- [ ] Criar endpoint para filtros operacionais: `GET /api/batches/{batch_id}/orders?status={status}`.
- [ ] Criar endpoint para marcar pedido como conferido pelo app: `PATCH /api/orders/{order_id}/check`.
- [ ] Criar endpoint para desfazer conferência, se necessário: `PATCH /api/orders/{order_id}/uncheck`.
- [ ] Criar endpoint para registrar tentativa de leitura no app: `POST /api/scan-events`.
- [ ] Criar endpoint para registrar histórico de movimentação: `POST /api/orders/{order_id}/events`.
- [ ] Criar endpoint para consultar histórico de um pedido: `GET /api/orders/{order_id}/events`.
- [ ] Criar endpoint para obter resumo do lote no app: `GET /api/batches/{batch_id}/summary`.
- [ ] Criar endpoint para listar pendentes no app: `GET /api/batches/{batch_id}/orders?checked=false`.
- [ ] Criar endpoint para listar conferidos no app: `GET /api/batches/{batch_id}/orders?checked=true`.
- [ ] Criar endpoint para listar divergências no app: `GET /api/batches/{batch_id}/issues`.
- [ ] Criar endpoint para cadastrar produto por SKU: `POST /api/products`.
- [ ] Criar endpoint para buscar produto por SKU: `GET /api/products/{sku}`.
- [ ] Criar endpoint para atualizar cadastro do produto: `PATCH /api/products/{sku}`.
- [ ] Criar endpoint para upload de imagem do produto: `POST /api/products/{sku}/image`.
- [ ] Criar endpoint para recuperar imagem do produto: `GET /api/products/{sku}/image`.
- [ ] Relacionar pedidos processados ao cadastro de produto por SKU.
- [ ] Exibir no app produto, SKU, quantidade, Order ID e rastreio após leitura.
- [ ] Exibir no app imagem do produto quando houver cadastro.
- [ ] Tratar no app quando o código lido não existir no lote.
- [ ] Tratar no app quando o pedido já estiver conferido.
- [ ] Tratar no app quando houver divergência entre guia e etiqueta.
- [ ] Tratar no app quando o celular estiver sem conexão com o servidor.
- [ ] Definir tempo limite de requisições do app para a API.
- [ ] Definir mensagens de erro amigáveis para falhas de rede.
- [ ] Definir se o app operará apenas online ou se terá fila offline.
- [ ] Criar rotina de sincronização caso seja necessário modo offline.
- [ ] Definir formato padrão de resposta JSON para o app.
- [ ] Definir códigos de erro padronizados da API.
- [ ] Definir logs de requisições feitas pelo app.
- [ ] Registrar dispositivo/origem da conferência quando vier do app.
- [ ] Registrar data e hora de cada conferência feita pelo app.
- [ ] Definir política de segurança para acesso do app à API local.
- [ ] Definir se haverá senha/token simples para dispositivos móveis.
- [ ] Criar validação para impedir conferência em lote errado.
- [ ] Criar validação para impedir leitura em lote fechado/finalizado.
- [ ] Criar endpoint para finalizar lote: `PATCH /api/batches/{batch_id}/finish`.
- [ ] Criar endpoint para reabrir lote, se permitido: `PATCH /api/batches/{batch_id}/reopen`.
- [ ] Criar endpoint para status geral da operação do dia: `GET /api/operation/status`.
- [ ] Testar comunicação app/API no mesmo Wi-Fi.
- [ ] Testar comunicação app/API com firewall ativo.
- [ ] Testar múltiplos celulares consultando o mesmo lote.
- [ ] Testar concorrência quando dois dispositivos tentam conferir o mesmo pedido.
- [ ] Garantir atualização da tela web quando um pedido for conferido pelo app.
- [ ] Definir se atualização será por recarregamento, polling ou WebSocket.
- [ ] Documentar configuração do IP do servidor no app.
- [ ] Documentar fluxo de uso do app junto com a plataforma web.

**Comentários**

Esta integração é uma etapa grande porque envolve aplicativo, API, banco, rede local, segurança, tratamento de erro, sincronização e consistência dos dados. O app não deve apenas ler um código; ele precisa consultar o lote correto, exibir as informações do pedido, registrar a conferência no banco e manter a plataforma web coerente com o que foi feito no celular.

## 19. Riscos Atuais

- [~] Variação de layout dos PDFs da Amazon.
- [~] Qualidade das imagens das etiquetas.
- [~] OCR pode falhar em alguns casos.
- [~] Associação por sequência exige cuidado.
- [~] Firewall/rede local podem exigir configuração no ambiente real.

**Comentários**

Os principais riscos estão ligados à confiabilidade da leitura dos PDFs e ao ambiente onde o sistema será instalado. Testes com muitos arquivos reais reduzem bastante esses riscos.

## 20. Próximo Marco Recomendado

- [ ] Rodada de testes com arquivos reais de diferentes dias.
- [ ] Identificar falhas de OCR.
- [ ] Ajustar mensagens de erro.
- [ ] Confirmar se a sequência guia/etiqueta sempre bate.
- [ ] Levantar ajustes de interface antes de evoluir app integrado.

**Comentários**

O próximo marco deve ser uma validação operacional real. Quanto mais arquivos forem testados, melhor será a calibração do OCR e das regras de tratamento de erro.

## Legenda

- `[x]` Concluído.
- `[ ]` Pendente.
- `[~]` Parcial, em validação ou dependente de teste real.
