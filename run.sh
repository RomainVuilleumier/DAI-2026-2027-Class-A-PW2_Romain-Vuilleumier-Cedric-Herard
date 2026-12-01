#!/bin/bash

# Creats the network
docker network create dactilo-net
# starts the server
docker run -d \
  --name dactilo-server \
  --network dactilo-net \
  -p 1234:1234/tcp \
  ghcr.io/<RomainVuilleumier>/dactilo:latest \
  server --tcp-port 1234 --maxLobbies 10 --playerperlobby 2 --textfile /app/dactilo.txt

# Pause to let the server Start
sleep 2

# Open a Gnome Terminal for each client
gnome-terminal --title="Diva (Client)" -- bash -c "docker run -it --rm \
                                                     --network dactilo-net \
                                                     ghcr.io/<RomainVuilleumier>/dactilo:latest \
                                                     client --host dactilo-server --tcp-port 1234 --user Diva"
gnome-terminal --title="Hammond (Client)" -- bash -c "docker run -it --rm \
                                                        --network dactilo-net \
                                                        ghcr.io/<RomainVuilleumier>/dactilo:latest \
                                                        client --host dactilo-server --tcp-port 1234 --user Hammond"
gnome-terminal --title="Hanzo (Client)" -- bash -c "docker run -it --rm \
                                                      --network dactilo-net \
                                                      ghcr.io/<RomainVuilleumier>/dactilo:latest \
                                                      client --host dactilo-server --tcp-port 1234 --user Hanzo"