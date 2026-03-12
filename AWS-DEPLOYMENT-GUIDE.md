# AWS Deployment Guide — MicroSpringBoot

> **Scope:** End-to-end guide for provisioning an Amazon EC2 instance, configuring your local machine, deploying the MicroSpringBoot fat JAR, and verifying the running application.
>
> **Last updated:** 2026-03-11
> **Maintained by:** _(your name)_

---

## Table of Contents

1. [Architecture Overview](#architecture-overview)
2. [Prerequisites](#prerequisites)
3. [Local Machine Setup](#local-machine-setup)
   - [3.1 Install Java 21](#31-install-java-21-local)
   - [3.2 Install Maven](#32-install-maven)
   - [3.3 SSH Key Permissions](#33-ssh-key-permissions)
4. [AWS EC2 Provisioning](#aws-ec2-provisioning)
   - [4.1 Launch Instance](#41-launch-instance)
   - [4.2 AMI Selection](#42-ami-selection)
   - [4.3 Instance Type](#43-instance-type)
   - [4.4 Key Pair](#44-key-pair)
   - [4.5 Network & Security Group](#45-network--security-group)
   - [4.6 Storage](#46-storage)
   - [4.7 Launch](#47-launch)
5. [EC2 Instance Setup](#ec2-instance-setup)
   - [5.1 Connect via SSH](#51-connect-via-ssh)
   - [5.2 Install Amazon Corretto 21](#52-install-amazon-corretto-21)
6. [Build & Deploy](#build--deploy)
   - [6.1 Build the Fat JAR Locally](#61-build-the-fat-jar-locally)
   - [6.2 Upload to EC2](#62-upload-to-ec2)
   - [6.3 Run the Server](#63-run-the-server)
   - [6.4 Run as Background Process](#64-run-as-background-process)
7. [Verify Deployment](#verify-deployment)
8. [Security Considerations](#security-considerations)
9. [Troubleshooting](#troubleshooting)
10. [Screenshot Checklist](#screenshot-checklist)
11. [Changelog](#changelog)

---

## Architecture Overview

```mermaid
graph LR
    Dev(["💻 Developer\nLocal Machine"])
    Git(["🐙 GitHub\nRepository"])
    EC2(["☁️ AWS EC2\nt2.micro\nAmazon Linux 2023"])
    Browser(["🌐 Browser\n/Tester"])

    Dev -->|"mvn package"| JAR["fat JAR"]
    JAR -->|"scp"| EC2
    Dev -->|"git push"| Git
    Browser -->|"HTTP :8080"| EC2
    EC2 -->|"java -jar"| App["MicroSpringBoot\n:8080"]
```

---

## Prerequisites

### Local machine

| Tool | Minimum version | Check |
|------|----------------|-------|
| Java (JDK) | 21 | `java -version` |
| Maven | 3.8 | `mvn -version` |
| Git | any | `git --version` |
| SSH client | built-in (Linux/macOS) or PuTTY (Windows) | `ssh -V` |

### AWS

| Requirement | Detail |
|---|---|
| AWS account | Free tier is sufficient |
| IAM user with EC2 permissions | Or root account (not recommended for production) |
| Key pair `.pem` file | Downloaded when the key pair was created |

---

## Local Machine Setup

### 3.1 Install Java 21 (Local)

**Linux (Ubuntu/Debian)**
```bash
sudo apt-get update
sudo apt-get install -y openjdk-21-jdk
java -version
```

**Linux (Fedora/RHEL)**
```bash
sudo dnf install java-21-openjdk-devel
java -version
```

**macOS (Homebrew)**
```bash
brew install openjdk@21
echo 'export PATH="/opt/homebrew/opt/openjdk@21/bin:$PATH"' >> ~/.zshrc
source ~/.zshrc
java -version
```

**Windows (winget)**
```powershell
winget install Microsoft.OpenJDK.21
java -version
```

Expected output (any platform):
```
openjdk version "21.x.x" ...
```

---

### 3.2 Install Maven

**Linux (Ubuntu/Debian)**
```bash
sudo apt-get install -y maven
mvn -version
```

**macOS (Homebrew)**
```bash
brew install maven
mvn -version
```

**Windows (winget)**
```powershell
winget install Apache.Maven
mvn -version
```

---

### 3.3 SSH Key Permissions

AWS rejects SSH connections if your `.pem` key file has loose permissions.
Run this **once** after downloading the key:

**Linux / macOS**
```bash
# Move the key to your .ssh directory (recommended)
mv ~/Downloads/vockey.pem ~/.ssh/vockey.pem

# Set strict read-only permissions for your user only
chmod 400 ~/.ssh/vockey.pem

# Verify
ls -l ~/.ssh/vockey.pem
# Expected: -r-------- 1 <your-user> ...
```

**Windows (PowerShell)**
```powershell
# Remove inherited permissions and grant read-only to current user
$keyPath = "$env:USERPROFILE\.ssh\vockey.pem"
icacls $keyPath /inheritance:r
icacls $keyPath /grant:r "$($env:USERNAME):R"
```

> ⚠️ If permissions are not set correctly, SSH will refuse the connection with:
> `WARNING: UNPROTECTED PRIVATE KEY FILE!`

---

## AWS EC2 Provisioning

### 4.1 Launch Instance

1. Log in to the [AWS Management Console](https://console.aws.amazon.com/).
2. Navigate to **EC2** → **Instances** → **Launch instances**.

---

### 4.2 AMI Selection

Under **Application and OS Images**:

| Field | Value |
|---|---|
| **Quick Start tab** | Amazon Linux |
| **AMI name** | Amazon Linux 2023 kernel-6.1 |
| **Image ID** | `ami-02dfbd4ff395f2a1b` |
| **Architecture** | x86_64 |
| **Virtualization** | HVM |
| **Root device** | EBS |
| **Boot mode** | uefi-preferred |

> ✅ Look for the **"Free tier eligible"** and **"Verified provider"** badges.

---

### 4.3 Instance Type

| Field | Value |
|---|---|
| **Instance type** | `t2.micro` |
| **Family** | t2 |
| **vCPU** | 1 |
| **Memory** | 1 GiB |
| **On-Demand pricing** | ~$0.0116 USD/hour (Linux) |
| **Free tier** | 750 hours/month |

> ❌ Do **not** choose `t2.nano` (512 MiB RAM) — the JVM startup alone can exceed available memory.

---

### 4.4 Key Pair

| Field | Value |
|---|---|
| **Key pair name** | `vockey` |
| **Type** | RSA |
| **Format** | `.pem` (Linux/macOS) or `.ppk` (PuTTY/Windows) |

> **If you already have `vockey.pem` on your machine:** select `vockey` from the dropdown — no action needed.
>
> **If you do not have it:** click **Create new key pair**, download the `.pem` file immediately. AWS only allows downloading it once.

---

### 4.5 Network & Security Group

Under **Network settings** → **Edit**:

| Field | Value |
|---|---|
| **VPC** | `vpc-050cd423d68a76c61` (default) |
| **Subnet** | No preference (default subnet) |
| **Auto-assign public IP** | **Enable** ← required for public access |

Under **Firewall (security groups)** → **Create security group** (name: `launch-wizard-1`):

| Type | Protocol | Port | Source | Purpose |
|------|----------|------|--------|---------|
| SSH | TCP | 22 | 0.0.0.0/0 | Terminal access |
| HTTP | TCP | 80 | 0.0.0.0/0 | Web traffic |
| HTTPS | TCP | 443 | 0.0.0.0/0 | Secure web traffic |
| Custom TCP | TCP | **8080** | 0.0.0.0/0 | **MicroSpringBoot app** |

> ⚠️ The default wizard only adds SSH/HTTP/HTTPS. You **must manually add port 8080** after the instance launches:
>
> 1. Go to **EC2 → Security Groups → launch-wizard-1 → Inbound rules → Edit inbound rules**.
> 2. Click **Add rule**.
> 3. Type: `Custom TCP` | Port: `8080` | Source: `0.0.0.0/0`.
> 4. Click **Save rules**.

![custom rulo on security group](imgs/custom-tcp-rule.png)
---

### 4.6 Storage

| Field | Value |
|---|---|
| **Volume** | 1x 8 GiB |
| **Type** | `gp3` |
| **IOPS** | 3000 (default) |
| **Encrypted** | Not encrypted (default) |

> 8 GiB is sufficient for the OS + JDK + application JAR.

---

### 4.7 Launch

Review the **Summary** panel:

| Setting | Expected value |
|---|---|
| Number of instances | 1 |
| AMI | Amazon Linux 2023 kernel-6.1 |
| Instance type | t2.micro |
| Security group | launch-wizard-1 (new) |
| Storage | 1 volume — 8 GiB |

Click **Launch instance**. AWS will display the instance ID (e.g. `i-0abc123def456`).

Navigate to **EC2 → Instances** and wait until:
- **Instance state** → `running`
- **Status checks** → `2/2 checks passed`

Note the **Public IPv4 address** — you will use it in all subsequent steps.

![ec2 instances](imgs/aws-ec2-instance.png)
## EC2 Instance Setup

### 5.1 Connect via SSH

**Linux / macOS**
```bash
ssh -i "~/.ssh/labsuser.pem" ec2-user@<EC2_PUBLIC_IP>
```

**Windows (PowerShell)**
```powershell
ssh -i "$env:USERPROFILE\.ssh\vockey.pem" ec2-user@<EC2_PUBLIC_IP>
```

Replace `<EC2_PUBLIC_IP>` with the public IPv4 from the EC2 dashboard (e.g. `54.123.45.67`).

On first connection, confirm the host fingerprint:
```
The authenticity of host '54.x.x.x' can't be established.
Are you sure you want to continue connecting (yes/no)? yes
```

You should see the Amazon Linux welcome banner:
```
   ,     #_
   ~\_  ####_        Amazon Linux 2023
  ~~  \_#####\
  ~~     \###|
  ~~       \#/ ___   https://aws.amazon.com/linux/amazon-linux-2023
   ~~       V~' '->
    ~~~         /
      ~~._.   _/
         _/ _/
       _/m/'
```

![succesful ssh connection](imgs/ssh-connection.png)
---

### 5.2 Install Amazon Corretto 21

Amazon Corretto is AWS's no-cost, production-ready OpenJDK distribution with long-term support.

**Option 1 — Headless (recommended for servers, no GUI dependencies)**
```bash
sudo yum install java-21-amazon-corretto-headless
```

**Option 2 — Headful (includes X11/ALSA, needed for desktop GUI apps)**
```bash
sudo yum install java-21-amazon-corretto
```

**Option 3 — Full JDK (includes `javac`, `jar`, and dev tools)**
```bash
sudo yum install java-21-amazon-corretto-devel
```

For this project, **Option 1 (headless)** is sufficient.

**Verify the installation**
```bash
java -version
```

Expected output:
```
openjdk version "21.0.10" 2026-01-20 LTS
OpenJDK Runtime Environment Corretto-21.0.10.7.1 (build 21.0.10+7-LTS)
OpenJDK 64-Bit Server VM Corretto-21.0.10.7.1 (build 21.0.10+7-LTS, mixed mode, sharing)
```

If `java -version` does not show Corretto, set it as the system default:
```bash
sudo alternatives --config java
# Select the Corretto entry from the list
```

![ssh cloud installed packages](imgs/aws-java-version.png)

**Uninstall (if needed)**
```bash
sudo yum remove java-21-amazon-corretto-headless
```

---

## Build & Deploy

### 6.1 Build the Fat JAR Locally

On your **local machine**:

```bash
cd other-web-server
mvn clean package
```

Verify the JAR was created:
```bash
ls -lh target/other-web-server-1.0-SNAPSHOT.jar
# Expected: something like -rw-r--r-- 1 user group 2.1M Mar 11 ...
```

The fat JAR bundles all classes, resources, and dependencies into a single file — no additional setup is needed on the EC2 instance beyond the JVM.

---

### 6.2 Upload to EC2

**Linux / macOS**
```bash
scp -i "~/.ssh/vockey.pem" \
    target/other-web-server-1.0-SNAPSHOT.jar \
    ec2-user@<EC2_PUBLIC_IP>:~/other-web-server.jar
```

**Windows (PowerShell)**
```powershell
scp -i "$env:USERPROFILE\.ssh\vockey.pem" `
    target\other-web-server-1.0-SNAPSHOT.jar `
    ec2-user@<EC2_PUBLIC_IP>:~/other-web-server.jar
```

Expected output:
```
other-web-server-1.0-SNAPSHOT.jar     100%  2148KB   1.2MB/s   00:01
```

Verify the upload on the EC2 instance:
```bash
ls -lh ~/other-web-server.jar
```
![upload jar t ec2 succesfully](imgs/change-ip-and-upload-jar.png)
---

### 6.3 Run the Server

On the **EC2 instance** (SSH session):

```bash
java -jar ~/other-web-server.jar
```

Expected startup output:
```
[MicroSpring] Discovered @RestController: com.cristian.microspring.app.HelloController
[MicroSpring] Discovered @RestController: com.cristian.microspring.app.GreetingController
[MicroSpring] Registered GET /App/  ->  HelloController#index()
[MicroSpring] Registered GET /App/pi  ->  HelloController#pi()
[MicroSpring] Registered GET /App/greeting  ->  GreetingController#greeting()
[MicroSpring] Registered GET /App/counter  ->  GreetingController#counter()
Server listening on http://localhost:8080
```

---
![aws server startup api](imgs/aws-server-startup.png)

### 6.4 Run as Background Process

To keep the server running after closing the SSH session:

**Option A — `nohup` (simple)**
```bash
nohup java -jar ~/other-web-server.jar > ~/app.log 2>&1 &
echo "Server PID: $!"

# Tail the logs
tail -f ~/app.log
```

**Option B — `screen` (interactive session)**
```bash
# Install screen if not present
sudo yum install screen -y

# Start a named session
screen -S microspring

# Run the server inside the session
java -jar ~/other-web-server.jar

# Detach from the session (server keeps running)
# Press: Ctrl + A, then D

# Reattach later
screen -r microspring
```

**Stop the server**
```bash
# Find the PID
ps aux | grep other-web-server

# Kill it
kill <PID>
```

---

## Verify Deployment

From your **local browser**, navigate to the following URLs (replace `<EC2_PUBLIC_IP>`):

| URL | Expected response | Status |
|-----|------------------|--------|
| `http://<EC2_PUBLIC_IP>:8080/` | Renders `index.html` | 200 |
| `http://<EC2_PUBLIC_IP>:8080/App/` | `Greetings from MicroSpringBoot!` | 200 |
| `http://<EC2_PUBLIC_IP>:8080/App/pi` | `3.141592653589793` | 200 |
| `http://<EC2_PUBLIC_IP>:8080/App/greeting` | `Hola World!` | 200 |
| `http://<EC2_PUBLIC_IP>:8080/App/greeting?name=Cristian` | `Hola Cristian!` | 200 |
| `http://<EC2_PUBLIC_IP>:8080/App/unknown` | `404 Not Found: ...` | 404 |

You can also test with `curl` from your local machine:
```bash
curl http://<EC2_PUBLIC_IP>:8080/App/greeting?name=Cristian
# Expected: Hola Cristian!
```

![aws browser greeting with http](imgs/aws-browser-greeting.png)

---

![aws ssh terminal connectino logs with requests](imgs/aws-request-logs.png)

## Security Considerations

| Risk | Recommendation |
|------|---------------|
| SSH open to `0.0.0.0/0` | Restrict the SSH inbound rule source to your own IP address only |
| Port 8080 open to all | Acceptable for this academic project; in production use a load balancer + HTTPS |
| No HTTPS | Add an SSL certificate via AWS Certificate Manager + Application Load Balancer for production |
| Key file exposure | Never commit `.pem` files to Git; add `*.pem` to `.gitignore` |
| Running as ec2-user | Acceptable; do not run the JVM as root |

---

## Troubleshooting

### Cannot connect via SSH

```
ssh: connect to host 54.x.x.x port 22: Connection timed out
```

**Cause:** Security group is missing the SSH inbound rule, or instance is not yet `running`.

**Fix:**
1. Check **EC2 → Instances → Instance state** → must be `running`.
2. Check **Security Group → Inbound rules** → TCP 22 must be allowed.

---

### Connection refused on port 8080

```
curl: (7) Failed to connect to 54.x.x.x port 8080: Connection refused
```

**Possible causes:**

| Cause | Fix |
|-------|-----|
| Port 8080 missing from security group | Add **Custom TCP 8080 0.0.0.0/0** to inbound rules |
| Server not running | SSH in and check `ps aux | grep java` |
| Server crashed on startup | Check `~/app.log` for errors |

---

### `OutOfMemoryError` on startup

**Cause:** Usually happens on t2.nano (512 MiB).

**Fix:** Use **t2.micro** (1 GiB). The JVM baseline footprint for this application is ~150–250 MiB.

---

### `UNPROTECTED PRIVATE KEY FILE` warning

```
@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@
@         WARNING: UNPROTECTED PRIVATE KEY FILE!          @
@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@
```

**Fix (Linux/macOS):**
```bash
chmod 400 ~/.ssh/vockey.pem
```

**Fix (Windows PowerShell):**
```powershell
icacls "$env:USERPROFILE\.ssh\vockey.pem" /inheritance:r
icacls "$env:USERPROFILE\.ssh\vockey.pem" /grant:r "$($env:USERNAME):R"
```

---

### `java: command not found` on EC2

Corretto is not installed or not in `PATH`.

```bash
sudo yum install java-21-amazon-corretto-headless
sudo alternatives --config java
```


## Changelog

| Date | Author | Change |
|------|--------|--------|
| 2026-03-11 | Cristian | Initial version — EC2 provisioning, Corretto 21, deploy steps |

---

*AREP – Distributed Systems · Escuela Colombiana de Ingeniería*
