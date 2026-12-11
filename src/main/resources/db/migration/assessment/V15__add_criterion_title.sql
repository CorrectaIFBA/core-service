-- Each criterion gets a short title (up to 10 words) that the result screens show in place of
-- the description. The description stays as the requirement the LLM evaluation reads.
--
-- The UPDATEs by id fill the titles written for the criteria that existed when this column was
-- added; they match nothing in other databases. Any other criterion gets the first 10 words of
-- its description, which faculty can edit afterwards.

ALTER TABLE assessment_question_criteria
    ADD COLUMN title TEXT;

UPDATE assessment_question_criteria AS criterion
SET title = written.title
FROM (VALUES
    ('7f000101-a249-1fec-81a2-494341030001', 'Ordenação de cada lista em O(n log n)'),
    ('7f000101-a249-1fec-81a2-49434f9f0002', 'Soma de cada lista calculada uma única vez'),
    ('7f000101-a249-1fec-81a2-494388340003', 'Ordenação sem copiar os elementos das listas'),
    ('7f000101-a249-1fec-81a2-4945573b0004', 'Leitura da linha em uma única passagem'),
    ('7f000101-a249-1fec-81a2-494594a90005', 'Crescimento geométrico no realloc'),
    ('7f000101-a249-1fec-81a2-4945c03b0006', 'Montagem da saída sem strcat em laço'),
    ('7f000101-a249-1fec-81a2-4945ef3a0007', 'Comparador sem overflow e sem trabalho extra'),
    ('7f000101-a249-1fec-81a2-4946193f0008', 'Memória auxiliar proporcional à entrada'),
    ('7f000101-a249-1fec-81a2-494636590009', 'Liberação de toda memória intermediária'),
    ('7f000101-a249-1fec-81a2-49466261000a', 'Tipos adequados para somas, tamanhos e índices'),
    ('7f000101-a249-1fec-81a2-49469af3000b', 'Sem processamento redundante nem printf de depuração')
) AS written (id, title)
WHERE criterion.id = written.id;

UPDATE assessment_question_criteria
SET title = array_to_string((regexp_split_to_array(trim(description), '\s+'))[1:10], ' ')
WHERE title IS NULL;

ALTER TABLE assessment_question_criteria
    ALTER COLUMN title SET NOT NULL;
