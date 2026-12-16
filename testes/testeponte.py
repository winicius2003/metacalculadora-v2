"""Testes de contrato. Nenhum destes testes inicializa um modelo."""
import importlib.util
import os
import secrets
import unittest
from unittest.mock import patch

with patch.dict(os.environ,{"CHAVE":secrets.token_hex(),"MODO":"alternativo","SERVICO":"llama"}):
    spec=importlib.util.spec_from_file_location("integracao","ponte/servidor.py")
    s=importlib.util.module_from_spec(spec)
    spec.loader.exec_module(s)


class Contrato(unittest.TestCase):
    def test_contexto_descartavel(self):
        a,b=s.Contexto("um"),s.Contexto("dois")
        a.add_turn("abc","oi","resposta")
        self.assertEqual([],b.history("abc"))
        self.assertEqual([],a.history("abc"))
        self.assertEqual("dois",b.recall("x")[0]["text"])
        self.assertNotEqual(a.recall("x"),b.recall("x"))

    def test_json_estrito(self):
        self.assertEqual("foco",s.validar('{"acao":"foco"}',["foco"]))
        for r in ['{}','[]','{"acao":"foco","valor":200}','{"acao":"teto"}','{"acao":"ritmo","acao":"foco"}','texto']:
            with self.assertRaises(ValueError):
                s.validar(r,["foco"])

    def test_sem_autorizacao_nao_ha_fallback(self):
        with patch.object(s,"MODO","experimental"),patch.dict(os.environ,{"PERMITIRHIBRIDO":"nao"}),patch.object(s,"inferir",side_effect=ValueError()) as inferir:
            with self.assertRaises(ValueError):
                s.decidir({},s.threading.Event())
            self.assertEqual(1,inferir.call_count)

    def test_fallback_explicito(self):
        with patch.object(s,"MODO","experimental"),patch.dict(os.environ,{"PERMITIRHIBRIDO":"sim"}),patch.object(s,"inferir",side_effect=[ValueError(),{"modo":"hibrido"}]) as inferir:
            self.assertEqual("hibrido",s.decidir({},s.threading.Event())["modo"])
            self.assertEqual(["experimental","hibrido"],[c.args[-1] for c in inferir.call_args_list])
