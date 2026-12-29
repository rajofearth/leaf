"""Internal regression only: generated document, never user-facing fidelity proof."""
from pathlib import Path
from docx import Document
from docx.enum.section import WD_SECTION_START, WD_ORIENT
from docx.shared import Inches
p=Path(__file__).parent/'fixtures';p.mkdir(exist_ok=True)
d=Document();d.settings.odd_and_even_pages_header_footer=True
s=d.sections[0];s.different_first_page_header_footer=True
s.header.paragraphs[0].text='Default heading'
s.first_page_header.paragraphs[0].text='First heading'
s.even_page_header.paragraphs[0].text='Even heading'
s.footer.paragraphs[0].text='Default footer'
s.first_page_footer.paragraphs[0].text='First footer'
s.even_page_footer.paragraphs[0].text='Even footer'
d.add_paragraph('First section');d.add_page_break();d.add_paragraph('Second page')
s2=d.add_section(WD_SECTION_START.NEW_PAGE);s2.orientation=WD_ORIENT.LANDSCAPE;s2.page_width=Inches(11);s2.page_height=Inches(8.5);s2.different_first_page_header_footer=True
s2.first_page_header.is_linked_to_previous=False;s2.first_page_header.paragraphs[0].text='Landscape first heading';d.add_paragraph('Landscape section')
d.save(p/'part-variants.docx')
