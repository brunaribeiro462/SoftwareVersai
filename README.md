# Conferencia de Expedicao Amazon

MVP web para cruzar Etiquetas de Envio e Guia de Remessa, consultar pedidos por codigo bipado e controlar a conferencia final.

## Fluxo

1. Upload dos PDFs de etiquetas e guia.
2. Leitura automatica dos Order IDs.
3. Cruzamento por pedido.
4. Consulta por codigo de rastreio ou Order ID.
5. Marcacao dos pedidos conferidos e resumo de divergencias.

## Stack

- FastAPI
- SQLite
- SQLAlchemy
- PyMuPDF
- HTML, CSS e JavaScript
- Docker Compose

## Rodar com Docker

Abra o Docker Desktop e rode:

```bash
docker compose up --build
```

Depois acesse:

- Site: http://localhost:8000
- API Docs: http://localhost:8000/docs
- Health check: http://localhost:8000/health

## Rodar no Windows pelo executavel

Na pasta do projeto, abra:

```text
IniciarConferenciaAmazon.exe
```

Ele cria o ambiente virtual se necessario, instala dependencias e inicia o servidor em `0.0.0.0:8000`.

Alternativa:

```text
INICIAR_SISTEMA.cmd
```

## API principal

- `POST /api/batches`
- `GET /api/batches/latest`
- `GET /api/batches/{id}`
- `GET /api/batches/{id}/scan/{code}`
- `PATCH /api/orders/{id}/check`
- `DELETE /api/batches/{id}`

## Observacao sobre os PDFs

O parser atual usa padroes comuns de Order ID, SKU, quantidade e rastreio. Para etiquetas em imagem, o sistema tenta OCR com Tesseract quando disponivel. Se o OCR nao estiver disponivel ou nao conseguir ler, usa associacao por sequencia quando a quantidade de paginas das etiquetas bate com a quantidade de pedidos da guia.

## Rodar localmente sem Docker

```bash
python -m venv .venv
.\.venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload
```
