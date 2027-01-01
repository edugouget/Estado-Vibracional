#!/usr/bin/env python3
"""Converte a planilha "Conecta EV" para o formato que o app Estado Vibracional lê.

Uso:
    python3 converter_conecta_ev.py "Conecta EV 2026-09.xlsx"
    python3 converter_conecta_ev.py "Conecta EV 2026-09.xlsx" saida.xlsx --sem-hora estimar

Cada aba com nome "MM-AAAA" é um mês; cada dia tem uma linha "Ponto" (notas) e, logo
abaixo, uma linha "Hora". A planilha original não é alterada. Não precisa instalar nada.

Depois, copie o arquivo criado para o celular e, no app, toque em Histórico > Vincular.
"""
import argparse
import re
import sys
import zipfile
from datetime import date, datetime, timedelta
from pathlib import Path
from xml.etree import ElementTree
from xml.sax.saxutils import escape

MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
PKG = "http://schemas.openxmlformats.org/package/2006"
TIPO = "application/vnd.openxmlformats-officedocument.spreadsheetml"
XML = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
EPOCA = date(1899, 12, 30)

DESCRICOES = [
    "Tentei instalar o EV, mas não senti nada.",
    "Percebi a energia circular com dificuldade.",
    "Percebi a energia circular com facilidade.",
    "Percebi o EV.",
    "Percebi o EV intensamente.",
]
ESTIMADO = "Horário estimado (sem hora na planilha Conecta EV)."


# ---------- leitura ----------

def texto_de(elemento):
    return "".join(t.text or "" for t in elemento.iter(f"{{{MAIN}}}t"))


def ler_abas(caminho):
    """Devolve {nome da aba: {(linha, coluna): valor}}, com números como float e o resto como texto."""
    with zipfile.ZipFile(caminho) as z:
        def xml(nome):
            return ElementTree.fromstring(z.read(nome))

        textos = []
        if "xl/sharedStrings.xml" in z.namelist():
            textos = [texto_de(si) for si in xml("xl/sharedStrings.xml").iter(f"{{{MAIN}}}si")]
        alvos = {r.get("Id"): r.get("Target") for r in xml("xl/_rels/workbook.xml.rels")}
        abas = {}
        for aba in xml("xl/workbook.xml").iter(f"{{{MAIN}}}sheet"):
            alvo = alvos[aba.get(f"{{{REL}}}id")]
            folha = xml(alvo[1:] if alvo.startswith("/") else f"xl/{alvo}")
            abas[aba.get("name")] = {
                posicao(c.get("r")): valor
                for c in folha.iter(f"{{{MAIN}}}c")
                if (valor := valor_de(c, textos)) not in (None, "")
            }
        return abas


def valor_de(celula, textos):
    tipo = celula.get("t", "n")
    if tipo == "inlineStr":
        return texto_de(celula).strip()
    v = celula.find(f"{{{MAIN}}}v")
    if v is None or not v.text:
        return None
    if tipo == "s":
        return textos[int(v.text)].strip()
    return float(v.text) if tipo == "n" else v.text.strip()


def posicao(ref):
    letras, linha = re.fullmatch(r"([A-Z]+)(\d+)", ref).groups()
    coluna = 0
    for letra in letras:
        coluna = coluna * 26 + ord(letra) - 64
    return int(linha), coluna


def nome_da_coluna(n):
    nome = ""
    while n:
        n, resto = divmod(n - 1, 26)
        nome = chr(65 + resto) + nome
    return nome


# ---------- conversão ----------

def ler_hora(valor):
    """Minutos desde a meia-noite, ou None se não for uma hora."""
    if isinstance(valor, float):
        return round(valor * 1440) if 0 <= valor and round(valor * 1440) < 1440 else None
    m = re.fullmatch(r"(\d{1,2})[:hH](\d{2})(?::\d{2})?", valor or "")
    return int(m[1]) * 60 + int(m[2]) if m and int(m[1]) < 24 and int(m[2]) < 60 else None


def ler_nota(valor):
    try:
        nota = float(valor)
    except (TypeError, ValueError):
        return None
    return int(nota) if nota in (0, 1, 2, 3, 4) else None


def estimar(horas):
    """Distribui por igual os horários que faltam entre o anterior e o seguinte conhecidos."""
    horas = list(horas)
    i = 0
    while i < len(horas):
        if horas[i] is not None:
            i += 1
            continue
        fim = i
        while fim < len(horas) and horas[fim] is None:
            fim += 1
        if i > 0 and fim < len(horas) and horas[fim] > horas[i - 1]:
            antes, passo = horas[i - 1], (horas[fim] - horas[i - 1]) / (fim - i + 1)
            for k in range(i, fim):
                horas[k] = round(antes + passo * (k - i + 1))
        i = fim
    return horas


def converter(abas, sem_hora):
    """Devolve (registros, avisos). Cada registro é (data e hora, nota, comentário)."""
    registros, avisos = [], []
    for aba, celulas in abas.items():
        m = re.fullmatch(r"\s*(\d{1,2})[-/. ](\d{4})\s*", aba)
        if not m:
            avisos.append(f'Aba "{aba}" ignorada: o nome não está no formato MM-AAAA.')
            continue
        mes, ano = int(m[1]), int(m[2])
        # As colunas dos EVs são as numeradas 1, 2, 3... na primeira linha.
        colunas = sorted(c for (l, c), v in celulas.items() if l == 1 and c > 3 and isinstance(v, float))
        linhas = sorted(l for (l, c), v in celulas.items() if c == 3 and str(v).lower() == "ponto")
        for linha in linhas:
            def onde(c):
                return f"{aba}, dia {celulas.get((linha, 1), '?'):g}, célula {nome_da_coluna(c)}{linha}" \
                    if isinstance(celulas.get((linha, 1)), float) else f"{aba}, célula {nome_da_coluna(c)}{linha}"

            usadas = [c for c in colunas if (linha, c) in celulas or (linha + 1, c) in celulas]
            if not usadas:
                continue
            try:
                dia = date(ano, mes, int(celulas[linha, 1]))
            except (KeyError, ValueError):
                avisos.append(f"{aba}, linha {linha}: dia inválido; linha não convertida.")
                continue
            lidas = [ler_hora(celulas.get((linha + 1, c))) for c in usadas]
            horas = estimar(lidas) if sem_hora == "estimar" else lidas
            for c, lida, hora in zip(usadas, lidas, horas):
                bruta = celulas.get((linha, c))
                nota = ler_nota(bruta)
                if nota is None:
                    motivo = "há hora, mas falta a nota" if bruta is None else f'nota "{bruta}" não é de 0 a 4'
                    avisos.append(f"{onde(c)}: {motivo}; não convertido.")
                elif hora is None:
                    escrito = celulas.get((linha + 1, c))
                    motivo = "sem hora" if escrito is None else f'hora "{escrito}"'
                    avisos.append(f"{onde(c)}: nota {nota} com {motivo}; não convertido.")
                else:
                    if lida is None:
                        avisos.append(f"{onde(c)}: nota {nota} com horário estimado em {hora // 60:02}:{hora % 60:02}.")
                    quando = datetime.combine(dia, datetime.min.time()) + timedelta(minutes=hora)
                    registros.append((quando, nota, ESTIMADO if lida is None else ""))
    registros.sort(key=lambda r: r[0])
    return registros, avisos


# ---------- gravação ----------

def gravar(registros, caminho):
    def texto(ref, valor, estilo=0):
        return f'<c r="{ref}" s="{estilo}" t="inlineStr"><is><t xml:space="preserve">{escape(valor)}</t></is></c>'

    linhas = ['<row r="1">' + "".join(
        texto(f"{'ABCDE'[i]}1", t, 1) for i, t in enumerate(["Data", "Hora", "Nota", "Descrição", "Comentário"])
    ) + "</row>"]
    for l, (quando, nota, comentario) in enumerate(registros, 2):
        minutos = quando.hour * 60 + quando.minute
        linhas.append(
            f'<row r="{l}"><c r="A{l}" s="2"><v>{(quando.date() - EPOCA).days}</v></c>'
            f'<c r="B{l}" s="3"><v>{minutos / 1440!r}</v></c><c r="C{l}"><v>{nota}</v></c>'
            + texto(f"D{l}", DESCRICOES[nota])
            + (texto(f"E{l}", comentario) if comentario else "") + "</row>"
        )
    partes = {
        "[Content_Types].xml": f'<Types xmlns="{PKG}/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="{TIPO}.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="{TIPO}.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="{TIPO}.styles+xml"/></Types>',
        "_rels/.rels": f'<Relationships xmlns="{PKG}/relationships"><Relationship Id="rId1" Type="{REL}/officeDocument" Target="xl/workbook.xml"/></Relationships>',
        "xl/workbook.xml": f'<workbook xmlns="{MAIN}" xmlns:r="{REL}"><sheets><sheet name="Registros" sheetId="1" r:id="rId1"/></sheets></workbook>',
        "xl/_rels/workbook.xml.rels": f'<Relationships xmlns="{PKG}/relationships"><Relationship Id="rId1" Type="{REL}/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="{REL}/styles" Target="styles.xml"/></Relationships>',
        "xl/styles.xml": f'<styleSheet xmlns="{MAIN}"><numFmts count="2"><numFmt numFmtId="164" formatCode="dd/mm/yyyy"/><numFmt numFmtId="165" formatCode="hh:mm"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="4"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs></styleSheet>',
        "xl/worksheets/sheet1.xml": f'<worksheet xmlns="{MAIN}"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols><col min="1" max="1" width="12" customWidth="1"/><col min="2" max="3" width="8" customWidth="1"/><col min="4" max="4" width="48" customWidth="1"/><col min="5" max="5" width="50" customWidth="1"/></cols><sheetData>{"".join(linhas)}</sheetData></worksheet>',
    }
    with zipfile.ZipFile(caminho, "w", zipfile.ZIP_DEFLATED) as z:
        for nome, corpo in partes.items():
            z.writestr(nome, XML + corpo)


def main():
    p = argparse.ArgumentParser(description="Converte a planilha Conecta EV para o app Estado Vibracional.")
    p.add_argument("entrada", type=Path, help="planilha Conecta EV (.xlsx)")
    p.add_argument("saida", type=Path, nargs="?", help='padrão: "<entrada> - para o app.xlsx", na mesma pasta')
    p.add_argument("--sem-hora", choices=["pular", "estimar"], default="pular",
                   help="notas sem hora: deixar de fora (padrão) ou estimar pelos horários vizinhos")
    a = p.parse_args()
    saida = a.saida or a.entrada.with_name(f"{a.entrada.stem} - para o app.xlsx")
    if saida.resolve() == a.entrada.resolve():
        sys.exit("A saída não pode ser a própria planilha original.")
    try:
        abas = ler_abas(a.entrada)
    except FileNotFoundError:
        sys.exit(f"Arquivo não encontrado: {a.entrada}")
    except (zipfile.BadZipFile, KeyError):
        sys.exit("O arquivo não é uma planilha .xlsx válida.")
    registros, avisos = converter(abas, a.sem_hora)
    for aviso in avisos:
        print("Atenção:", aviso)
    if not registros:
        sys.exit("Nenhum registro encontrado; nada foi gravado.")
    gravar(registros, saida)
    print(f"{len(registros)} registros gravados em: {saida}")


if __name__ == "__main__":
    main()
