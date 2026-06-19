@echo off
setlocal
cd /d "%~dp0"

if not exist ".venv\Scripts\python.exe" (
  echo Criando ambiente virtual...
  python -m venv .venv
)

echo Instalando/validando dependencias...
".venv\Scripts\python.exe" -m pip install -r requirements.txt

if not exist "data" mkdir data
if not exist "uploads" mkdir uploads

echo.
echo Sistema Conferencia Amazon
echo Local: http://127.0.0.1:8000
echo Rede:  use o IP deste computador na porta 8000
echo.
echo Para parar, feche esta janela ou pressione Ctrl+C.
echo.

".venv\Scripts\python.exe" -m uvicorn app.main:app --host 0.0.0.0 --port 8000
