# Public Website Repo Setup — Keep App Private, Site Public

You asked to keep `R766746/NovaIptv` private but still host the website via GitHub Pages (which on free accounts requires a public repo). Solution: create a second **public** repo that hosts only the website + APK releases, while the private repo stays private and pushes APKs to the public one.

## Architecture

```
Private: R766746/NovaIptv (private)
  - app source, store assets, docs/ (optional)
  - builds APKs on tag v*
  - workflow release-to-public.yml pushes APKs to public repo Releases via PAT

Public:  R766746/vesper-website (public)  <-- you will create this
  - only website files: index.html, privacy.html, terms.html, changelog.html, assets/, screenshots/
  - GitHub Pages enabled (public)
  - Releases contain public APKs: app-release.apk, app-debug.apk
  - Live at https://r766746.github.io/vesper-website/
```

### Why this solves your problem
- Private repo stays private (source not exposed)
- Public repo is public, so Pages works without "make repo public" prompt
- APKs are public via public repo Releases (private repo Releases are not downloadable anonymously)

---

## Step 1: Create public repo (you do this in GitHub UI)

1. Go to https://github.com/new
2. Owner: `R766746`
3. Repository name: `vesper-website` (or `Vesper`, `vesper-player`, etc. — if you pick different, update workflows)
4. Description: `Vesper IPTV Player website - APK downloads, privacy policy, changelog`
5. Visibility: **Public** (required for Pages on free plan)
6. **Do NOT** initialize with README/license/gitignore (we will push existing files)
7. Click Create repository

You will get an empty repo URL: `https://github.com/R766746/vesper-website.git`

### Give Arena access to new repo
- If Arena GitHub App was installed with "All repositories", it already has access.
- If you limited to selected repos, go to:
  GitHub → Settings → Applications → Installed GitHub Apps → Arena AI → Configure → Repository access → Add `vesper-website` (or switch to All repositories) → Save
- This allows the agent to push workflows and site files.

---

## Step 2: Push website files to public repo

You have two options:

### Option A: Let me (Arena agent) push for you (after you grant permission)
Once you created the public repo and gave Arena access, tell me the exact repo name (e.g., `vesper-website`). I will:
```bash
cd /home/user/vesper-website
git remote add origin https://github.com/R766746/vesper-website.git
git branch -M main
git push -u origin main
```
Then enable Pages via Actions workflow.

**To grant me permission to create/push workflows:**
- When you reconnect GitHub in Arena, you must allow `workflows` permission. GitHub shows a checkbox "Allow writing workflows" or the app requests `workflows` scope. Without it, push fails with:
  `refusing to allow a GitHub App to create or update workflow without workflows permission`
- Reconnect: Arena → Settings → GitHub → Reconnect → check "Workflow" permission / allow all.

### Option B: Push manually (works without granting me extra perms)
From your local machine where you have the private repo cloned:

```bash
# 1. Clone the new public repo
git clone https://github.com/R766746/vesper-website.git
cd vesper-website

# 2. Copy website files from private repo docs/
# If you have private repo cloned at ../NovaIptv:
cp -r ../NovaIptv/docs/* ./
cp ../NovaIptv/docs/.nojekyll ./  # if exists

# OR use the prepared folder from this sandbox:
# Download /home/user/vesper-website as zip from Arena file viewer, unzip into this repo

# 3. Add Pages workflow
mkdir -p .github/workflows
cat > .github/workflows/pages.yml <<'YML'
name: Deploy site to GitHub Pages
on:
  push:
    branches: [main]
  workflow_dispatch:
permissions:
  contents: read
  pages: write
  id-token: write
concurrency:
  group: "pages"
  cancel-in-progress: false
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/configure-pages@v5
      - uses: actions/upload-pages-artifact@v3
        with:
          path: .
  deploy:
    environment:
      name: github-pages
      url: ${{ steps.deployment.outputs.page_url }}
    runs-on: ubuntu-latest
    needs: build
    steps:
      - id: deployment
        uses: actions/deploy-pages@v4
YML

# 4. Commit and push
git add .
git commit -m "feat: initial public website for Vesper"
git branch -M main
git push -u origin main
```

### Enable Pages
- Go to `https://github.com/R766746/vesper-website/settings/pages`
- Source: **GitHub Actions** (not branch)
- Wait 1-2 minutes, site will be at `https://r766746.github.io/vesper-website/`

---

## Step 3: Connect private app repo to public website repo for APK publishing

We need a PAT so private repo CI can publish releases to public repo.

### Create PAT
1. Go to https://github.com/settings/tokens/new (classic token)
2. Note: `vesper-public-publish`
3. Expiration: 1 year (or no expiration if you prefer)
4. Scopes: check `repo` (full control of private and public repos) — this allows pushing releases to public repo
5. Generate token, copy it (starts with `ghp_...`)

### Add PAT as secret to PRIVATE repo
1. Go to `https://github.com/R766746/NovaIptv/settings/secrets/actions`
2. New repository secret:
   - Name: `PUBLIC_REPO_PAT`
   - Value: paste your PAT
3. Also add secret (optional):
   - Name: `PUBLIC_REPO`
   - Value: `R766746/vesper-website` (if you used different name, put that)

### How it works
- Private repo has workflow `.github/workflows/release-to-public.yml`
- On push tag `v1.0.0`:
  - Builds `app-release.apk` + `app-debug.apk`
  - Creates release in private repo (for your own history)
  - Uses `PUBLIC_REPO_PAT` to create release in public repo `vesper-website` with same APKs
- Public site's JS fetches `api.github.com/repos/R766746/vesper-website/releases/latest` to show download button

Test:
```bash
git tag v1.0.0
git push origin v1.0.0
# Watch Actions in private repo, then check public repo Releases
```

---

## Step 4: (Optional) Auto-sync website files from private to public

If you want website edits in private repo `docs/` to auto-sync to public repo:

Add workflow in private repo `.github/workflows/sync-website.yml`:

```yaml
name: Sync docs/ to public website repo
on:
  push:
    branches: [main]
    paths: [docs/**]
  workflow_dispatch:
jobs:
  sync:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Checkout public repo
        uses: actions/checkout@v4
        with:
          repository: R766746/vesper-website
          token: ${{ secrets.PUBLIC_REPO_PAT }}
          path: public
      - name: Copy docs
        run: |
          rsync -av --delete docs/ public/ --exclude .git
          cp docs/.nojekyll public/ 2>/dev/null || true
      - name: Commit & push
        run: |
          cd public
          git config user.name "github-actions[bot]"
          git config user.email "github-actions[bot]@users.noreply.github.com"
          git add .
          git commit -m "sync: update website from private repo docs/" || exit 0
          git push
```

---

## How to give me (Arena agent) permission to create new repo

Currently `gh repo create` fails with `Resource not accessible by integration (createRepository)` — the GitHub App token doesn't have repo creation permission.

**To fix:**
1. In Arena, go to Settings → Connected Accounts → GitHub → **Reconnect**
2. During OAuth, GitHub will show permissions requested. Ensure you allow:
   - `repo` (full repo access)
   - `workflow` (update GitHub Actions workflows)
   - `admin:repo_hook` (if shown)
3. Also, install the Arena GitHub App on your account:
   - https://github.com/settings/installations → Find Arena → Configure → Repository access → Select **All repositories** or at least include both `NovaIptv` and future `vesper-website` → Save
4. After reconnecting, I can run:
   ```bash
   gh repo create R766746/vesper-website --public --description "Vesper website"
   ```
   and push.

If you don't want to grant repo creation, just create the public repo manually via GitHub UI (Step 1) and then tell me its name — I can push the prepared site files (needs workflows permission).

---

## Summary checklist

- [ ] Create public repo `R766746/vesper-website` (public) via GitHub UI
- [ ] Grant Arena GitHub App access to it (Settings → Applications → Arena → Configure)
- [ ] Reconnect GitHub in Arena with `workflows` permission (to allow pushing `.github/workflows/`)
- [ ] Tell agent the public repo name, or manually push `/home/user/vesper-website` folder
- [ ] Enable Pages in public repo: Settings → Pages → Source: GitHub Actions
- [ ] Create PAT with `repo` scope, add as `PUBLIC_REPO_PAT` secret in private repo
- [ ] Push tag `v1.0.0` in private repo to trigger APK build + publish to public repo
- [ ] Verify site at `https://r766746.github.io/vesper-website/` shows Download button

Contact: vesper_player@proton.me
