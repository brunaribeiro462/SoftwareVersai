# Manual de Instalacao e Configuracao

Sistema: Conferencia de Expedicao Amazon

Data: 22/05/2026

## 1. Visao Geral

Este sistema roda em um computador principal e pode ser acessado por outros computadores ou celulares na mesma rede.

O sistema possui:

- Tela web para upload da Guia de Remessa e das Etiquetas de Envio.
- API local para processamento e consulta.
- Banco SQLite local.
- Leitura e cruzamento dos pedidos por Order ID.
- Tela de conferencia e resumo da expedicao.

## 2. Requisitos

No computador principal:

- Windows 10 ou superior.
- Python 3.11 ou superior.
- Acesso a rede local.
- Opcional: Docker Desktop, caso queira rodar via Docker.

Para acessar de outro dispositivo:

- Estar na mesma rede do computador principal.
- Acessar pelo navegador usando o IP do computador principal.

## 3. Instalacao Local com Python

Abra o PowerShell na pasta do projeto:

```powershell
cd D:\TCC_BRUNA
```

Crie o ambiente virtual:

```powershell
python -m venv .venv
```

Ative o ambiente virtual:

```powershell
.\.venv\Scripts\activate
```

Instale as dependencias:

```powershell
pip install -r requirements.txt
```

Crie as pastas locais, se ainda nao existirem:

```powershell
mkdir data
mkdir uploads
```

## 4. Como Rodar o Sistema Localmente

### Opcao recomendada: executavel

Na pasta do projeto, de dois cliques em:

```text
IniciarConferenciaAmazon.exe
```

O executavel faz automaticamente:

- cria o ambiente virtual `.venv`, se ainda nao existir;
- instala as dependencias do `requirements.txt`;
- cria as pastas `data` e `uploads`;
- inicia o servidor em `0.0.0.0:8000`;
- abre o navegador no endereco local.

Tambem existe uma alternativa simples em script:

```text
INICIAR_SISTEMA.cmd
```

### Opcao manual

Para rodar apenas no proprio computador:

```powershell
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Nesse modo, acesse:

```text
http://127.0.0.1:8000
```

Para permitir acesso por outros computadores ou celulares na mesma rede:

```powershell
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

Esse e o modo recomendado para uso na empresa.

## 5. Instalacao com Docker

Se o Docker Desktop estiver instalado e aberto, rode:

```powershell
docker compose up --build
```

Depois acesse:

```text
http://127.0.0.1:8000
```

Para outros dispositivos na rede, use o IP do computador principal:

```text
http://IP-DO-COMPUTADOR:8000
```

Exemplo:

```text
http://192.168.0.199:8000
```

## 6. Como Descobrir o IP do Computador Principal

No computador onde o sistema esta rodando, abra o PowerShell e execute:

```powershell
ipconfig
```

Procure o campo:

```text
Endereco IPv4
```

Exemplo:

```text
Endereco IPv4 . . . . . . . . . . . . : 192.168.0.199
```

Nesse exemplo, outros dispositivos devem acessar:

```text
http://192.168.0.199:8000
```

## 7. Liberar a Porta no Firewall do Windows

Para acessar de outro computador ou celular, normalmente e necessario liberar a porta `8000` no Firewall do Windows.

Passo a passo:

1. Abra o menu iniciar do Windows.
2. Pesquise por `Firewall do Windows Defender`.
3. Clique em `Configuracoes avancadas`.
4. Entre em `Regras de Entrada`.
5. Clique em `Nova Regra`.
6. Escolha `Porta`.
7. Selecione `TCP`.
8. Informe a porta `8000`.
9. Escolha `Permitir a conexao`.
10. Marque pelo menos a rede `Privada`.
11. De um nome para a regra:

```text
Sistema Conferencia Amazon - Porta 8000
```

Depois disso, tente acessar novamente pelo outro dispositivo.

## 8. Teste de Funcionamento

No computador principal, acesse:

```text
http://127.0.0.1:8000/health
```

Se estiver funcionando, deve aparecer:

```json
{"status":"ok"}
```

Em outro computador ou celular, acesse:

```text
http://IP-DO-COMPUTADOR:8000/health
```

Exemplo:

```text
http://192.168.0.199:8000/health
```

Se aparecer `{"status":"ok"}`, o acesso pela rede esta funcionando.

## 9. Como Usar o Sistema

1. Acesse a tela inicial:

```text
http://127.0.0.1:8000
```

ou, em outro dispositivo:

```text
http://IP-DO-COMPUTADOR:8000
```

2. Envie o PDF das Etiquetas de Envio.
3. Envie o PDF da Guia de Remessa.
4. Clique para ler e cruzar os pedidos.
5. Verifique o resumo:

- Etiquetas lidas.
- Pedidos na guia.
- Pedidos que deram certo.
- Erros encontrados.

6. Na etapa de separacao, consulte um pedido por Order ID.
7. Na etapa de conferencia, marque os pedidos como conferidos.
8. Na etapa de resumo, confira pendencias e divergencias.

## 10. Observacao Sobre a Leitura das Etiquetas

Nos testes atuais, a Guia de Remessa veio com texto pesquisavel e foi lida diretamente.

As Etiquetas de Envio vieram como imagem dentro do PDF. Por isso, o sistema tenta usar OCR para ler o texto da etiqueta, como Order ID e rastreio.

No Windows, para o OCR funcionar localmente, e necessario instalar o Tesseract OCR e deixar o comando `tesseract` disponivel no PATH do sistema.

No Docker, o Tesseract ja e instalado pela imagem do projeto.

Se o OCR nao estiver instalado ou nao conseguir ler a etiqueta, o sistema usa uma regra de sequencia:

- se a quantidade de paginas das etiquetas for igual a quantidade de pedidos da guia, o sistema associa a primeira etiqueta ao primeiro pedido da guia, a segunda etiqueta ao segundo pedido, e assim por diante.

Essa regra foi adotada porque a cliente informou que a Guia de Remessa normalmente vem na mesma sequencia das etiquetas.

## 11. Dados e Banco Local

O banco utilizado e SQLite.

Quando rodando localmente, os dados ficam na pasta:

```text
data
```

Os PDFs enviados ficam na pasta:

```text
uploads
```

Essas pastas devem ser preservadas para manter o historico.

## 12. Backup Simples

Para fazer backup manual:

1. Pare o sistema.
2. Copie a pasta `data`.
3. Copie a pasta `uploads`.
4. Salve em um local seguro, como HD externo, pasta de rede ou nuvem.

Sugestao de nome:

```text
backup_conferencia_amazon_AAAA-MM-DD
```

Exemplo:

```text
backup_conferencia_amazon_2026-05-22
```

## 13. Solucao de Problemas

### O site nao abre no computador principal

Verifique:

- Se o servidor esta rodando.
- Se a porta usada e `8000`.
- Se o comando foi executado dentro da pasta correta.

Teste:

```text
http://127.0.0.1:8000/health
```

### O site abre no computador principal, mas nao abre em outro dispositivo

Verifique:

- Se o sistema foi iniciado com `--host 0.0.0.0`.
- Se o outro dispositivo esta na mesma rede.
- Se o IP usado esta correto.
- Se a porta `8000` foi liberada no firewall.
- Se a rede da empresa bloqueia comunicacao entre dispositivos.

### O upload funciona, mas aparece erro na leitura

Possiveis causas:

- PDFs fora do padrao esperado.
- PDF sem texto pesquisavel.
- Guia e etiquetas com quantidades diferentes.
- Layout novo da Amazon.

Nesse caso, sera necessario ajustar o parser usando os PDFs reais.

### As etiquetas nao mostram rastreio

Isso acontece porque as etiquetas testadas vieram como imagem.

Para ler rastreio automaticamente, sera necessario adicionar:

- OCR; ou
- leitura de codigo de barras/QR Code.

## 14. Enderecos Importantes

Tela principal:

```text
http://127.0.0.1:8000
```

Documentacao da API:

```text
http://127.0.0.1:8000/docs
```

Teste de saude:

```text
http://127.0.0.1:8000/health
```

Tela pela rede local:

```text
http://IP-DO-COMPUTADOR:8000
```

## 15. Comandos Uteis

Rodar localmente apenas no computador:

```powershell
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Rodar localmente para acesso na rede:

```powershell
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

Rodar com Docker:

```powershell
docker compose up --build
```

Parar Docker:

```powershell
docker compose down
```

Instalar dependencias:

```powershell
pip install -r requirements.txt
```
