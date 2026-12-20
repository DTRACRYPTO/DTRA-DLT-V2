#!/usr/bin/env python3
import re
import sys
import os

def sanitize_text(text: str) -> str:
    # Replace unicode characters
    replacements = [
        ('•', '*'),
        ('©', '(c)'),
        ('—', '--'),
        ('–', '-'),
        ('“', '"'),
        ('”', '"'),
        ('‘', "'"),
        ('’', "'"),
        ('≤', '<='),
        ('≥', '>='),
        ('→', '->'),
        ('←', '<-'),
        ('·', '*'),
        ('≈', '~='),
        ('≠', '!='),
        ('★', '*'),
        ('…', '...'),
        ('\\le', '<='),
        ('\\ge', '>='),
        ('\\bar', ''),
        ('\\alpha', 'alpha'),
        ('\\beta', 'beta'),
        ('\\varepsilon', 'epsilon'),
        ('\\sum', 'sum'),
        ('\\infty', 'inf'),
        ('\\mathbb{Z}', 'Z'),
        ('\\pmod', 'mod'),
        ('$', ''),
    ]
    for old, new in replacements:
        text = text.replace(old, new)
    
    # Remove markdown link formatting [text](url) -> text
    text = re.sub(r'\[([^\]]+)\]\([^\)]+\)', r'\1', text)
    # Remove bold/italic markers
    text = re.sub(r'\*\*([^*]+)\*\*', r'\1', text)
    text = re.sub(r'\*([^*]+)\*', r'\1', text)
    text = re.sub(r'`([^`]+)`', r'\1', text)
    
    # Strip any remaining non-ASCII characters
    text = ''.join(c if 32 <= ord(c) < 127 else ' ' for c in text)
    return text

def escape_pdf(text: str) -> str:
    # PDF literal string escaping: backslash first, then parentheses
    text = text.replace('\\', '\\\\')
    text = text.replace('(', '\\(')
    text = text.replace(')', '\\)')
    return text

def wrap_line(line: str, max_chars: int = 90):
    if len(line) <= max_chars:
        return [line]
    words = line.split(' ')
    lines = []
    cur = []
    cur_len = 0
    for w in words:
        if cur_len + len(w) + (1 if cur else 0) <= max_chars:
            cur.append(w)
            cur_len += len(w) + (1 if len(cur) > 1 else 0)
        else:
            if cur:
                lines.append(' '.join(cur))
            cur = [w]
            cur_len = len(w)
    if cur:
        lines.append(' '.join(cur))
    return lines

def layout_markdown(md_text: str):
    lines = md_text.splitlines()
    elements = [] # list of (font_tag, size, text, dy_before, dy_after)
    
    in_code = False
    for raw in lines:
        stripped = raw.strip()
        if stripped.startswith('```'):
            in_code = not in_code
            continue
        if in_code:
            san = sanitize_text(raw)
            elements.append(('/F3', 7.0, san[:105], 0, 9.5))
            continue
        if not stripped:
            elements.append(('/F1', 8.2, '', 0, 6.0))
            continue
        if stripped.startswith('# '):
            san = sanitize_text(stripped[2:])
            for chunk in wrap_line(san, 60):
                elements.append(('/F2', 13.5, chunk, 6, 17.0))
        elif stripped.startswith('## '):
            san = sanitize_text(stripped[3:])
            for chunk in wrap_line(san, 65):
                elements.append(('/F2', 11.0, chunk, 8, 14.5))
        elif stripped.startswith('### '):
            san = sanitize_text(stripped[4:])
            for chunk in wrap_line(san, 75):
                elements.append(('/F2', 9.2, chunk, 6, 12.5))
        elif stripped.startswith('---'):
            elements.append(('/F3', 7.0, '-' * 85, 4, 10.0))
        elif stripped.startswith('|'):
            san = sanitize_text(stripped)
            elements.append(('/F3', 6.8, san[:105], 0, 8.8))
        elif stripped.startswith('> '):
            san = sanitize_text(stripped[2:])
            for chunk in wrap_line(san, 88):
                elements.append(('/F1', 8.0, '> ' + chunk, 0, 10.5))
        else:
            san = sanitize_text(stripped)
            for chunk in wrap_line(san, 90):
                elements.append(('/F1', 8.2, chunk, 0, 11.0))
    return elements

def paginate(elements, header_title: str):
    # Two passes: first pass to count pages, second to produce page content
    top_y = 744.0
    bot_y = 44.0
    
    pages = [] # list of list of (font, size, x, y, text)
    cur_page = []
    y = top_y
    
    for font, size, text, dy_before, dy_after in elements:
        if not text and dy_after <= 6.5: # blank line
            if y - dy_after < bot_y:
                pages.append(cur_page)
                cur_page = []
                y = top_y
            else:
                y -= dy_after
            continue
            
        if y - dy_before - dy_after < bot_y:
            pages.append(cur_page)
            cur_page = []
            y = top_y
            
        y -= dy_before
        cur_page.append((font, size, 46.0, y, text))
        y -= dy_after
        
    if cur_page:
        pages.append(cur_page)
        
    total_pages = len(pages)
    
    # Build PDF page streams
    page_streams = []
    for page_idx, page_items in enumerate(pages):
        stream_parts = []
        # Header
        esc_head = escape_pdf(header_title)
        stream_parts.append(f"BT /F1 7.2 Tf 46 764 Td ({esc_head}) Tj ET\n")
        # Footer
        footer_text = f"Page {page_idx + 1} of {total_pages}  |  (c) 2026 Safeth Ministries  |  DTRA Quantum"
        esc_foot = escape_pdf(footer_text)
        stream_parts.append(f"BT /F1 7.2 Tf 46 26 Td ({esc_foot}) Tj ET\n")
        
        # Body
        for font, size, x, y_pos, text in page_items:
            if not text:
                continue
            esc_text = escape_pdf(text)
            stream_parts.append(f"BT {font} {size} Tf {x} {y_pos:.1f} Td ({esc_text}) Tj ET\n")
            
        page_streams.append(''.join(stream_parts).encode('latin1', errors='replace'))
        
    return page_streams

def build_pdf(page_streams, out_filepath: str):
    num_pages = len(page_streams)
    # Object IDs:
    # 1: Catalog
    # 2: Pages
    # 3: F1
    # 4: F2
    # 5: F3
    # For page i (0..num_pages-1):
    #   stream obj id = 6 + 2*i
    #   page obj id   = 7 + 2*i
    
    kids = [f"{7 + 2*i} 0 R" for i in range(num_pages)]
    kids_str = ' '.join(kids)
    
    objects = {} # id -> bytes
    objects[1] = b"<< /Type /Catalog /Pages 2 0 R >>"
    objects[2] = f"<< /Type /Pages /Kids [{kids_str}] /Count {num_pages} >>".encode('ascii')
    objects[3] = b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
    objects[4] = b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>"
    objects[5] = b"<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>"
    
    for i, p_stream in enumerate(page_streams):
        stream_id = 6 + 2*i
        page_id = 7 + 2*i
        stream_obj = f"<< /Length {len(p_stream)} >>\nstream\n".encode('ascii') + p_stream + b"endstream"
        objects[stream_id] = stream_obj
        page_obj = f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> /Contents {stream_id} 0 R >>".encode('ascii')
        objects[page_id] = page_obj
        
    max_id = 5 + 2 * num_pages
    
    # Write PDF file and track byte offsets
    with open(out_filepath, 'wb') as f:
        f.write(b"%PDF-1.4\n")
        offsets = {}
        for obj_id in range(1, max_id + 1):
            offsets[obj_id] = f.tell()
            f.write(f"{obj_id} 0 obj\n".encode('ascii'))
            f.write(objects[obj_id])
            f.write(b"\nendobj\n")
            
        xref_offset = f.tell()
        f.write(f"xref\n0 {max_id + 1}\n".encode('ascii'))
        f.write(b"0000000000 65535 f \n")
        for obj_id in range(1, max_id + 1):
            f.write(f"{offsets[obj_id]:010d} 00000 n \n".encode('ascii'))
            
        f.write(f"trailer\n<< /Size {max_id + 1} /Root 1 0 R >>\nstartxref\n{xref_offset}\n%%EOF\n".encode('ascii'))
    
    print(f"Generated {out_filepath}: {num_pages} pages, {os.path.getsize(out_filepath)} bytes")

def main():
    # 1. Generate WHITEPAPER.pdf
    if os.path.exists("WHITEPAPER.md"):
        with open("WHITEPAPER.md", "r", encoding="utf-8") as f:
            wp_text = f.read()
        wp_elements = layout_markdown(wp_text)
        wp_streams = paginate(wp_elements, "DTRA Quantum Technical White Paper v18.0 (Protocol v3 | Contracts v2.1.0 | App v35.0)")
        build_pdf(wp_streams, "WHITEPAPER.pdf")
        
    # 2. Generate DTRA_QUANTUM_ARTICLE.pdf
    if os.path.exists("DTRA_QUANTUM_ARTICLE.md"):
        with open("DTRA_QUANTUM_ARTICLE.md", "r", encoding="utf-8") as f:
            art_text = f.read()
        art_elements = layout_markdown(art_text)
        art_streams = paginate(art_elements, "DTRA Quantum Technical Overview (Contracts v2.1.0 | App v35.0)")
        build_pdf(art_streams, "DTRA_QUANTUM_ARTICLE.pdf")

    # 3. Generate USER_GUIDE.pdf
    if os.path.exists("USER_GUIDE.md"):
        with open("USER_GUIDE.md", "r", encoding="utf-8") as f:
            ug_text = f.read()
        ug_elements = layout_markdown(ug_text)
        ug_streams = paginate(ug_elements, "DTRA Quantum User Guide (Contracts v2.1.0 | App v35.0)")
        build_pdf(ug_streams, "USER_GUIDE.pdf")

if __name__ == "__main__":
    main()
