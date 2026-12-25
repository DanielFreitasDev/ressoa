"""Uma caixinha Bluetooth de mentira para o emulador: recebe o som do app, tem os botões e lê o nome da música.

Uso: <pasta>/bin/python tools/caixinha_virtual.py [nome] [endereço] [porta dos comandos]

Precisa do Bumble, do Google, em um ambiente só dele: `python3 -m venv <pasta>` e `<pasta>/bin/pip install "bumble[android]==0.0.236"`. Com
um emulador já ligado, ela entra no mesmo rádio simulado que ele usa e aparece no Bluetooth dele como uma caixinha comum. O nome importa:
o app conhece os modelos. As provas estão em `tools/caixinha.py`, que também a pareia.

Os comandos entram por TCP em 127.0.0.1, um por linha, e a resposta sai em JSON: `toca`, `pausa`, `para`, `avanca` e `volta` são os botões
dela; `ficha` lê a música e o estado que o celular informa; `grava <arquivo.sbc>` guarda o som que chega e `grava` fecha o arquivo;
`desliga` e `liga <endereço do celular>` fazem o que dizem; `estado` conta o resto.
"""

import asyncio
import json
import logging
import sys
import time

from bumble import a2dp, avc, avdtp, avrcp
from bumble.core import PhysicalTransport
from bumble.device import Device, DeviceConfiguration
from bumble.hci import Address
from bumble.pairing import PairingConfig
from bumble.transport import open_transport

NOME = sys.argv[1] if len(sys.argv) > 1 else "JBL Go 4"
ENDERECO = sys.argv[2] if len(sys.argv) > 2 else "F0:F1:F2:F3:F4:F5"
PORTA = int(sys.argv[3]) if len(sys.argv) > 3 else 7655
CAIXA_DE_SOM = 0x240414  # a classe com que o Android desenha uma caixa, e não um fone
SBC = a2dp.SbcMediaCodecInformation
BOTOES = {
    "toca": avc.PassThroughFrame.OperationId.PLAY,
    "pausa": avc.PassThroughFrame.OperationId.PAUSE,
    "para": avc.PassThroughFrame.OperationId.STOP,
    "avanca": avc.PassThroughFrame.OperationId.FORWARD,
    "volta": avc.PassThroughFrame.OperationId.BACKWARD,
}


def diz(*partes) -> None:
    print(time.strftime("%H:%M:%S"), *partes, flush=True)


class Caixinha:
    def __init__(self) -> None:
        self.conexao = self.controle = self.arquivo = self.dispositivo = self.ouvinte = None
        self.pacotes = 0
        self.fluxo = "fechado"

    def capacidades(self) -> avdtp.MediaCodecCapabilities:
        return avdtp.MediaCodecCapabilities(
            media_type=avdtp.AVDTP_AUDIO_MEDIA_TYPE,
            media_codec_type=a2dp.A2DP_SBC_CODEC_TYPE,
            media_codec_information=SBC(
                sampling_frequency=SBC.SamplingFrequency.SF_44100 | SBC.SamplingFrequency.SF_48000,
                channel_mode=SBC.ChannelMode.JOINT_STEREO | SBC.ChannelMode.STEREO,
                block_length=SBC.BlockLength.BL_16,
                subbands=SBC.Subbands.S_8,
                allocation_method=SBC.AllocationMethod.LOUDNESS,
                minimum_bitpool_value=2,
                maximum_bitpool_value=53,
            ),
        )

    def servicos(self) -> dict:
        return {
            0x00010001: a2dp.make_audio_sink_service_sdp_records(0x00010001),
            0x00010002: avrcp.ControllerServiceSdpRecord(0x00010002).to_service_attributes(),
            0x00010003: avrcp.TargetServiceSdpRecord(0x00010003, supported_features=2).to_service_attributes(),
        }

    def ligou(self, conexao) -> None:
        diz("ligada a", conexao.peer_address)
        self.conexao = conexao
        conexao.on("disconnection", self.desligou)

    def desligou(self, motivo) -> None:
        diz("desligada", motivo)
        self.conexao, self.fluxo = None, "fechado"

    def som(self, protocolo) -> None:
        destino = protocolo.add_sink(self.capacidades())
        for evento, estado in (("start", "tocando"), ("suspend", "parado"), ("stop", "parado"), ("rtp_channel_close", "fechado")):
            destino.on(evento, lambda estado=estado: self.muda(estado))
        destino.on("rtp_packet", self.chegou)

    def muda(self, estado: str) -> None:
        diz("fluxo", estado)
        self.fluxo = estado

    def chegou(self, pacote) -> None:
        self.pacotes += 1
        if self.arquivo:
            self.arquivo.write(pacote.payload[1:])  # o primeiro byte só conta os quadros do pacote

    async def aperta(self, botao: str) -> str:
        for apertado in (True, False):
            resposta = await asyncio.wait_for(self.controle.send_key_event(BOTOES[botao], apertado), 5)
            await asyncio.sleep(0.05)
        return str(resposta.response)

    async def ficha(self) -> dict:
        item = avrcp.MediaAttributeId
        pedidos = [item.TITLE, item.ARTIST_NAME, item.ALBUM_NAME, item.PLAYING_TIME]
        itens = await asyncio.wait_for(self.controle.get_element_attributes(0, pedidos), 5)
        estado = await asyncio.wait_for(self.controle.get_play_status(), 5)
        return {i.attribute_id.name: i.attribute_value for i in itens} | {
            "estado": estado.play_status.name, "lugar_ms": estado.song_position, "duracao_ms": estado.song_length}

    async def liga(self, endereco: str) -> str:
        conexao = await self.dispositivo.connect(endereco, transport=PhysicalTransport.BR_EDR)
        await conexao.authenticate()
        await conexao.encrypt()
        protocolo = await avdtp.Protocol.connect(conexao)
        self.ouvinte.set_server(conexao, protocolo)
        self.som(protocolo)
        await self.controle.connect(conexao)
        return "ligada"

    async def comando(self, linha: str):
        nome, _, resto = linha.partition(" ")
        if nome in BOTOES:
            return await self.aperta(nome)
        if nome == "ficha":
            return await self.ficha()
        if nome == "liga":
            return await self.liga(resto)
        if nome == "desliga":
            if self.conexao:
                await self.conexao.disconnect()
            return "desligada"
        if nome == "grava":
            if self.arquivo:
                self.arquivo.close()
            self.arquivo = open(resto, "wb") if resto else None
            return "gravando" if resto else "gravação fechada"
        if nome == "estado":
            celular = str(self.conexao.peer_address).split("/")[0] if self.conexao else None
            return {"celular": celular, "fluxo": self.fluxo, "pacotes": self.pacotes, "nome": NOME}
        raise ValueError(f"não conheço o comando {nome}")

    async def atende(self, leitor, escritor) -> None:
        while linha := (await leitor.readline()).decode().strip():
            try:
                resposta = await self.comando(linha)
            except Exception as erro:  # noqa: BLE001 — quem pediu recebe o erro, e a caixinha segue ligada
                resposta = {"erro": f"{type(erro).__name__}: {erro}"}
            escritor.write((json.dumps(resposta, ensure_ascii=False) + "\n").encode())
            await escritor.drain()
        escritor.close()

    async def roda(self) -> None:
        async with await open_transport("android-netsim") as (entrada, saida):
            config = DeviceConfiguration()
            config.name, config.address = NOME, Address(ENDERECO)
            config.class_of_device = CAIXA_DE_SOM
            config.classic_enabled, config.le_enabled = True, False
            self.dispositivo = Device.from_config_with_hci(config, entrada, saida)
            self.dispositivo.sdp_service_records = self.servicos()
            self.dispositivo.pairing_config_factory = lambda _: PairingConfig(mitm=False)
            await self.dispositivo.power_on()
            self.dispositivo.on("connection", self.ligou)
            self.ouvinte = avdtp.Listener.for_device(self.dispositivo)
            self.ouvinte.on("connection", self.som)
            self.controle = avrcp.Protocol(avrcp.Delegate(supported_events=[avrcp.EventId.VOLUME_CHANGED]))
            self.controle.listen(self.dispositivo)
            await self.dispositivo.set_discoverable(True)
            await self.dispositivo.set_connectable(True)
            diz(NOME, "pronta em", self.dispositivo.public_address)
            async with await asyncio.start_server(self.atende, "127.0.0.1", PORTA):
                await entrada.terminated


if __name__ == "__main__":
    logging.basicConfig(level=logging.WARNING)
    asyncio.run(Caixinha().roda())
