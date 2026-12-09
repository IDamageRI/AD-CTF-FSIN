#!/bin/bash
set -euo pipefail

PASS="${CTF_SSH_PASSWORD:-ctf-ssh-change-me}"
echo "ctf:${PASS}" | chpasswd

ln -sfn /opt/vulnbox /home/ctf/vulnbox
chown -R ctf:ctf /home/ctf /opt/vulnbox 2>/dev/null || true

exec /usr/sbin/sshd -D -e
