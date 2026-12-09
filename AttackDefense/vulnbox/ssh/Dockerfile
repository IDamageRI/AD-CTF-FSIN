FROM debian:bookworm-slim

RUN apt-get update \
    && apt-get install -y --no-install-recommends openssh-server sudo bash curl ca-certificates docker.io docker-compose \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p /var/run/sshd \
    && sed -i 's/#PermitRootLogin.*/PermitRootLogin no/' /etc/ssh/sshd_config \
    && sed -i 's/#PasswordAuthentication.*/PasswordAuthentication yes/' /etc/ssh/sshd_config \
    && useradd -m -s /bin/bash ctf \
    && echo 'ctf ALL=(root) NOPASSWD:/usr/local/bin/vulnctl' > /etc/sudoers.d/ctf \
    && chmod 440 /etc/sudoers.d/ctf

COPY entrypoint.sh /entrypoint.sh
COPY vulnctl /usr/local/bin/vulnctl
RUN sed -i 's/\r$//' /entrypoint.sh && chmod +x /entrypoint.sh
RUN sed -i 's/\r$//' /usr/local/bin/vulnctl && chmod +x /usr/local/bin/vulnctl

EXPOSE 22
ENTRYPOINT ["/entrypoint.sh"]
