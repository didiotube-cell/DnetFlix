# DnetFlix (Android TV)

Player de listas com visual no estilo Netflix, **só para Android TV** (controle remoto).
Sem cadastro, sem login, sem pagamento. Você adiciona a sua lista e assiste.
O app não traz nenhum conteúdo: ele só toca o que está nas listas que você adicionar.

## Como gerar o APK
1. Crie um repositório no GitHub e envie **todo o conteúdo** desta pasta (incluindo `.github`).
2. Aba **Actions** > **Gerar APK** (roda sozinho a cada envio). Baixe **dnetflix-apk** em *Artifacts*.
3. Para um link direto (bom pro app Downloader da TV), crie uma *tag* `v1.0`: o APK aparece em **Releases**.

## Instalar na TV
Pelo app **Downloader** (link do APK) ou por ADB: `adb connect IP_DA_TV` e `adb install dnetflix.apk`.

## O que tem
- **Listas**: Xtream Codes (servidor, usuário, senha), M3U/M3U8 por link, arquivo M3U e P2P. Várias listas salvas; renomear, editar, atualizar e remover.
- Detecta link `get.php?username=...&password=...` e converte para Xtream sozinho.
- Organiza em **Canais ao vivo, Filmes e Séries**, com linhas por categoria, Em alta, Continuar assistindo e Minha lista.
- **Detalhes** com pôster, sinopse, temporadas e episódios. **Busca** por nome ou categoria.
- **Player**: continuar de onde parou, legendas, troca de áudio, qualidade, proporção, zapear canais (setas cima/baixo), próximo episódio.
- **EPG** (agora e a seguir) nos canais ao vivo de listas Xtream.
- **Perfis** locais (favoritos e histórico próprios) e **controle dos pais** com PIN.
- **Atualização automática** da lista ao abrir (se passaram mais de 6 horas).

## P2P Binstream
O Binstream (TVBus) usa um SDK próprio, que a Binstream distribui. Ele não vem neste projeto.
O app já reconhece links `tvbus://`, `p2p://` e `binstream://`, mostra "Via: rede P2P" no player e manda o link
para um **gateway** configurável em Ajustes (ex.: `http://127.0.0.1:8902/play?link={link}`).
Para o SDK nativo, é só trocar o corpo de `P2p.resolve` em `P2p.kt` pela chamada do SDK.

## Se o app não aparecer no menu de apps
Ele aparece como app de Android TV. Em TV Box genérica (sem Android TV), me avise para liberar também o ícone normal.
