#!/bin/bash
# Push prepared website to public repo R766746/vesper-website
# Usage: ./scripts/push-to-public.sh [public_repo_name]
# Default: vesper-website
set -e

PUBLIC_REPO_NAME=${1:-vesper-website}
OWNER="R766746"
PUBLIC_REPO="$OWNER/$PUBLIC_REPO_NAME"
WEBSITE_DIR="/home/user/vesper-website"

if [ ! -d "$WEBSITE_DIR/.git" ]; then
  echo "Website dir $WEBSITE_DIR not found or not a git repo"
  exit 1
fi

cd "$WEBSITE_DIR"

echo "=== Vesper public website push ==="
echo "Source: $WEBSITE_DIR"
echo "Target: $PUBLIC_REPO"
echo ""

# Check if remote exists
if git remote | grep -q origin; then
  git remote remove origin
fi

git remote add origin "https://github.com/$PUBLIC_REPO.git"
git branch -M main

echo "Pushing to $PUBLIC_REPO..."
git push -u origin main

echo ""
echo "Done! Enable Pages at https://github.com/$PUBLIC_REPO/settings/pages"
echo "Source: GitHub Actions"
echo "Site will be at https://$OWNER.github.io/$PUBLIC_REPO_NAME/"
