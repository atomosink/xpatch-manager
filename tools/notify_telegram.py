import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

if hasattr(sys.stdout, 'reconfigure'):
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')

API = 'https://api.telegram.org/bot{token}/{method}'
MAX_MESSAGE = 1500
MAX_CAPTION = 1024
MAX_RETRIES = 5


def truncate(text: str, limit: int) -> str:
    if len(text) <= limit:
        return text
    return text[:limit - 3] + '...'


def post_form(url: str, fields: dict) -> dict:
    req = urllib.request.Request(url, data=urllib.parse.urlencode(fields).encode(), method='POST')
    req.add_header('Content-Type', 'application/x-www-form-urlencoded')
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode('utf-8'))


def post_file(url: str, fields: dict, file_path: str) -> dict:
    boundary = '----telegram-boundary'
    body = bytearray()
    for name, value in fields.items():
        body += f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode('utf-8')
    body += (
        f'--{boundary}\r\n'
        f'Content-Disposition: form-data; name="document"; filename="{Path(file_path).name}"\r\n'
        'Content-Type: application/vnd.android.package-archive\r\n\r\n'
    ).encode('utf-8')
    body += Path(file_path).read_bytes() + b'\r\n'
    body += f'--{boundary}--\r\n'.encode('utf-8')
    req = urllib.request.Request(url, data=bytes(body), method='POST')
    req.add_header('Content-Type', f'multipart/form-data; boundary={boundary}')
    with urllib.request.urlopen(req, timeout=120) as resp:
        return json.loads(resp.read().decode('utf-8'))


def send(fn, what: str) -> int:
    delay = 5
    for attempt in range(1, MAX_RETRIES + 1):
        try:
            resp = fn()
            code = 0
        except urllib.error.HTTPError as e:
            code = e.code
            resp = {'ok': False, 'description': e.read().decode('utf-8', 'replace')[:200]}
        except Exception as e:
            code = 0
            resp = {'ok': False, 'description': str(e)}
        if resp.get('ok'):
            print(f'{what}成功')
            return 0
        print(f'{what}失败（第 {attempt}/{MAX_RETRIES} 次）：{resp}')
        if code and code != 429 and not 500 <= code < 600:
            print('不可重试的错误，终止')
            return 1
        if attempt < MAX_RETRIES:
            time.sleep(delay)
            delay *= 2
    return 1


def build_text(message: str, author: str, commit_url: str, version_line: str, status: str) -> str:
    body = truncate(message, MAX_MESSAGE)
    if status != 'success':
        return (
            f'❌ XPatch 构建失败\n\n{body}\n\n'
            f'by {author}\n排查日志: {commit_url}'
        )
    parts = [body, '', f'by {author}']
    if version_line:
        parts.append(version_line)
    parts.append(f'See commit detail here: {commit_url}')
    return 'New push to GitHub!\n\n' + '\n'.join(parts)


def main() -> int:
    token = os.environ.get('BOT_TOKEN', '').strip()
    chat_id = os.environ.get('CHANNEL_ID', '').strip()
    if not token or not chat_id:
        raise SystemExit('缺少 BOT_TOKEN 或 CHANNEL_ID 环境变量')

    message = os.environ.get('COMMIT_MESSAGE', '').strip()
    sha = os.environ.get('COMMIT_SHA', '').strip()
    author = os.environ.get('COMMIT_AUTHOR', '').strip() or os.environ.get('COMMIT_ACTOR', 'unknown')
    repo = os.environ.get('REPOSITORY_URL', '').rstrip('/')
    commit_url = os.environ.get('COMMIT_URL', '').strip() or f'{repo}/commit/{sha}'
    if not message:
        ref = os.environ.get('GIT_REF_NAME', '').strip()
        if ref.startswith('v'):
            message = f'Release {ref}'
        elif sha:
            message = f'Build for {sha}'
        else:
            message = 'Build'

    version = os.environ.get('APP_VERSION', '').strip()
    version_code = os.environ.get('APP_VERSION_CODE', '').strip()
    if version and version_code:
        version_line = f'版本: {version} ({version_code})'
    elif version:
        version_line = f'版本: {version}'
    else:
        version_line = ''

    text = build_text(
        message,
        author,
        commit_url,
        version_line,
        os.environ.get('BUILD_STATUS', 'success'),
    )

    apk = os.environ.get('APK_PATH', '').strip()
    if apk and Path(apk).is_file():
        caption = truncate(text, MAX_CAPTION)
        rc = send(
            lambda: post_file(
                API.format(token=token, method='sendDocument'),
                {'chat_id': chat_id, 'caption': caption},
                apk,
            ),
            'APK 推送',
        )
    else:
        rc = send(
            lambda: post_form(
                API.format(token=token, method='sendMessage'),
                {'chat_id': chat_id, 'text': text},
            ),
            '通知发送',
        )
    return rc


if __name__ == '__main__':
    raise SystemExit(main())
