# How to Push Resona to a GitHub Repository

You have two easy ways to publish this Android project to your GitHub account.

---

## Option 1: Direct Sync from Google AI Studio (Fastest)

1. Click the **GitHub** button in the chat or workspace toolbar.
2. Sign in to GitHub and authorize repository access when prompted.
3. Create a new repository (e.g., `resona-music-player`) or select an existing empty repository.
4. Click **Push / Sync** — AI Studio will commit and upload the full Android project automatically.

---

## Option 2: Manual Push via Git CLI

If you exported the project as a ZIP or are working locally in Android Studio:

### 1. Create an empty repository on GitHub
- Go to [https://github.com/new](https://github.com/new).
- Name it `resona-music-player`.
- Leave **Add a README**, **.gitignore**, and **license** unchecked (we already provide them).
- Click **Create repository**.

### 2. Initialize Git in the project root
Open a terminal inside the extracted project folder and run:

```bash
git init
git branch -M main
```

### 3. Verify sensitive files are ignored
Ensure your `.gitignore` excludes local secrets and build caches:
- `.env`
- `local.properties`
- `debug.keystore` / `*.jks`
- `build/` and `.gradle/`

*(Note: Never commit API keys or signing keystores to a public repository.)*

### 4. Stage, commit, and push
Replace `<YOUR_USERNAME>` with your GitHub username:

```bash
git add .
git commit -m "Initial commit: Resona offline-first Android music player"
git remote add origin https://github.com/<YOUR_USERNAME>/resona-music-player.git
git push -u origin main
```

### 5. Optional: Copy the README to repository root
If you want GitHub to display the polished README automatically on your repository homepage:

```bash
cp github_guide/README.md README.md
git add README.md
git commit -m "Add root README"
git push
```

---

## Useful Follow-Up Commands

- Check status: `git status`
- Pull latest changes: `git pull origin main`
- Push new updates:
  ```bash
  git add .
  git commit -m "Describe your change"
  git push
  ```
