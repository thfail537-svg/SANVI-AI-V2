#!/data/data/com.termux/files/usr/bin/bash
set -e

PROJECT="$HOME/sanvi-ai-v2"
cd "$PROJECT"

mkdir -p android/app/src/main/java/com/sanvi/ai
mkdir -p android/app/src/main/res/values
mkdir -p .github/workflows

echo "SANVI AI V2 project folders created."
echo "Workspace: $PROJECT"
echo "Old SANVI project untouched."
