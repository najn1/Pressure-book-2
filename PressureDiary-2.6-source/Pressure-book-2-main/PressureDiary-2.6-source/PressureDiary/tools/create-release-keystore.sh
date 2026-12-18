#!/usr/bin/env bash
# Создаёт ПОСТОЯННЫЙ ключ подписи Pressure Diary. Запускать один раз, на своём компьютере.
# Потеря этого файла или паролей = невозможность обновлять приложение поверх установленного.
# Храните копию в менеджере паролей и на отдельном носителе. Никогда не коммитьте .jks в репозиторий.
set -euo pipefail

KEYSTORE="${1:-pressure-diary-release.jks}"
ALIAS="${2:-pressurediary}"

if [ -e "$KEYSTORE" ]; then
  echo "Файл $KEYSTORE уже существует. Новый ключ не создаётся, чтобы не затереть действующий." >&2
  exit 1
fi

keytool -genkeypair -v \
  -keystore "$KEYSTORE" -alias "$ALIAS" \
  -keyalg RSA -keysize 4096 -validity 36500 \
  -dname "CN=Pressure Diary, O=Pressure Diary, C=RU"

echo
echo "=== SHA-256 отпечаток сертификата (секрет RELEASE_CERT_SHA256, без двоеточий, строчными) ==="
keytool -list -v -keystore "$KEYSTORE" -alias "$ALIAS" | awk -F'SHA256: ' '/SHA256:/ {gsub(":","",$2); print tolower($2)}'
echo
echo "=== Секреты GitHub (Settings → Secrets and variables → Actions) ==="
echo "RELEASE_KEYSTORE_BASE64 : $(basename "$KEYSTORE") в base64 (команда ниже)"
echo "RELEASE_KEYSTORE_PASSWORD, RELEASE_KEY_ALIAS ($ALIAS), RELEASE_KEY_PASSWORD, RELEASE_CERT_SHA256"
echo
echo "Если установлен GitHub CLI (gh auth login):"
echo "  base64 -w0 $KEYSTORE | gh secret set RELEASE_KEYSTORE_BASE64"
echo "  gh secret set RELEASE_KEYSTORE_PASSWORD"
echo "  gh secret set RELEASE_KEY_ALIAS --body $ALIAS"
echo "  gh secret set RELEASE_KEY_PASSWORD"
echo "  gh secret set RELEASE_CERT_SHA256 --body <отпечаток выше>"
