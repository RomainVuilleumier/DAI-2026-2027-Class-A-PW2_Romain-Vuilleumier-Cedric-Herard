#!/bin/bash

#stops and delete the server
docker stop dactilo-server && docker rm dactilo-server
#stops and delete the network
docker network rm dactilo-net