/** Letters of the content in one message; the computer takes longer ones, but a phone's line may be slow. */
const PART = 200_000;

function base64(bytes) {
  let text = '';
  for (let i = 0; i < bytes.length; i += 0x2000) text += String.fromCharCode(...bytes.subarray(i, i + 0x2000));
  return btoa(text);
}

/**
 * Sends kifus to the computer, which takes them in with the last message (GamesForPhone.bring): small ones together,
 * large ones in parts.
 * @param ask (question) => the computer's answer
 * @param told (part) how much is sent, from 0 to 1
 */
export async function bring(files, ask, told = () => {}, part = PART) {
  const all = files.reduce((sum, f) => sum + f.size, 0) || 1;
  const most = Math.floor((part * 3) / 4);
  let batch = [];
  let letters = 0;
  let first = true;
  let sent = 0;
  let read = 0;
  const send = async (last) => {
    told(sent / all);
    await ask({ do: 'games', act: 'bring', first, last, files: batch });
    first = false;
    sent = read;
    batch = [];
    letters = 0;
  };
  for (const file of files) {
    for (let from = 0; from === 0 || from < file.size; from += most) {
      const bytes = new Uint8Array(await file.slice(from, from + most).arrayBuffer());
      const content = base64(bytes);
      if (batch.length && letters + content.length > part) await send(false);
      batch.push([file.name, content, from > 0]);
      letters += content.length + file.name.length;
      read += bytes.length;
    }
  }
  await send(true);
}
